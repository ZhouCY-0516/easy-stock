#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""存易通演示数据 fixture —— 一条命令把「入库两笔 → 盘亏 2 → 出库 185」造好。

为什么单独一个脚本（而不是让你手动点页面）：
  - M4 出库、M5 冲销、M6 预警/盘点、统计报表，全都建立在这同一套数上：
        入库 100@18.00 + 100@20.00  →  库存 200 / 均价 19.0000 / 总值 3800.0000
        盘点实盘 198（盘亏 2）      →  库存 198 / 均价 19.0000 / 总值 3762.0000（D13 均价不变）
        出库 185@26.00 审核通过     →  库存  13 / 均价 19.0000 / 总值  247.0000
        成本 185 × 19.0000 = 3515.00，毛利 4810.00 − 3515.00 = 1295.00
        阈值 20、当前 13 → 手动扫描后 LOW 预警缺口 7（开发约定第 7 条：后端算好下发）
    每次手工点一遍不仅慢，还很容易漏掉「制单人 ≠ 审核人」导致审核报 409。
  - 脚本**可重复执行**：默认先把业务表清到空基线（账号只留 admin），再按固定顺序灌数，
    所以跑第二遍、第三遍得到的 id 与单号完全一致（TRUNCATE 会重置 AUTO_INCREMENT）。

依赖：Python 3.8+ 标准库 + 本机 mysql 客户端（只用于清库与最后的一致性自检）。
      不需要 pip install 任何东西。

典型用法：
    # 用默认 easy_stock 库、默认 8080 端口
    python scripts/seed-demo-data.py

    # 用独立库 + 独立端口（推荐：不干扰别人正在联调的同一套库）
    python scripts/seed-demo-data.py --base-url http://127.0.0.1:8081/api --db easy_stock_fx

    # 只看要删什么、不真动手
    python scripts/seed-demo-data.py --dry-run

    # 保留现有数据（库非空则直接报错退出，不会半途插一半）
    python scripts/seed-demo-data.py --keep

    # 额外输出一段 JSON，方便别的脚本吃
    python scripts/seed-demo-data.py --json

前置条件：后端已启动（admin 账号由 AdminBootstrap 在启动时创建/补齐）。
数据库口令：优先 --mysql-password，其次环境变量 MYSQL_PWD，
            最后自动读 easy-stock-server/src/main/resources/application-local.yml。
"""

import argparse
import datetime
import json
import os
import platform
import re
import shutil
import subprocess
import tempfile
import sys
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 单据日期用「今天」：单号里的 yyyyMMdd 取的是制单日，用当天才能和页面上的单号对上
TODAY = datetime.date.today().isoformat()

# 清库顺序：先业务后档案；biz_order_item 有指向 biz_order 的外键，必须先清
RESET_SQL = [
    "SET FOREIGN_KEY_CHECKS = 0",
    "TRUNCATE TABLE biz_order_item",
    "TRUNCATE TABLE biz_order",
    "TRUNCATE TABLE inv_transaction",
    "TRUNCATE TABLE inv_stock",
    "TRUNCATE TABLE stock_alert_record",
    "TRUNCATE TABLE base_product",
    "TRUNCATE TABLE base_customer",
    "TRUNCATE TABLE base_supplier",
    "TRUNCATE TABLE base_category",
    "DELETE FROM sys_user WHERE username <> 'admin'",
    "SET FOREIGN_KEY_CHECKS = 1",
]

BUSINESS_TABLES = ["biz_order", "biz_order_item", "inv_transaction", "inv_stock",
                   "base_product", "base_customer", "base_supplier", "base_category"]


# ----------------------------------------------------------------------------
# HTTP
# ----------------------------------------------------------------------------

class Api:
    def __init__(self, base_url):
        self.base = base_url.rstrip("/")
        # 显式禁用代理：本机常配了 HTTP_PROXY，会把 127.0.0.1 的请求劫持走，
        # 表现为 ConnectionResetError / 502，排查起来极浪费时间
        self.opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def call(self, method, path, token=None, body=None):
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json;charset=UTF-8"}
        if token:
            headers["Authorization"] = "Bearer " + token
        req = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        try:
            with self.opener.open(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            raise SystemExit("HTTP %s：%s %s\n%s" % (e.code, method, path, e.read().decode("utf-8", "ignore")))
        except urllib.error.URLError as e:
            raise SystemExit("连不上后端 %s（%s）。请先启动 easy-stock-server。" % (self.base, e.reason))

    def ok(self, method, path, token=None, body=None):
        payload = self.call(method, path, token, body)
        if payload.get("code") != 0:
            raise SystemExit("%s %s 失败：[%s] %s"
                             % (method, path, payload.get("code"), payload.get("message")))
        return payload.get("data")

    def raw(self, path, token):
        """取原始响应文本 —— 金额/单价的**小数位形态**只能从这里看（json.loads 会变成 float）。"""
        req = urllib.request.Request(self.base + path, headers={"Authorization": "Bearer " + token})
        with self.opener.open(req, timeout=30) as resp:
            return resp.read().decode("utf-8")

    def login(self, username, password):
        data = self.ok("POST", "/auth/login", body={"username": username, "password": password})
        return data["token"]


# ----------------------------------------------------------------------------
# MySQL（只用于清库 + 事后自检；灌数一律走 HTTP，保证与页面录入同一条代码路径）
# ----------------------------------------------------------------------------

def find_mysql(explicit=None):
    if explicit:
        return explicit
    if platform.system() == "Windows":
        candidates = [
            r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
            r"C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe",
            r"C:\Program Files (x86)\MySQL\MySQL Server 8.0\bin\mysql.exe",
        ]
        for path in candidates:
            if os.path.isfile(path):
                return path
    for name in ("mysql", "/usr/bin/mysql", "/usr/local/bin/mysql", "/opt/homebrew/bin/mysql"):
        if shutil.which(name):
            return name
    raise SystemExit("找不到 mysql 客户端，请用 --mysql 指定完整路径。")


def read_local_password():
    """从 application-local.yml 读本机口令，省得用户再敲一遍（该文件不入库）。"""
    path = os.path.join(ROOT, "easy-stock-server", "src", "main", "resources", "application-local.yml")
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        for line in f:
            m = re.match(r"\s*password:\s*(\S+)\s*$", line)
            if m:
                return m.group(1).strip("'\"")
    return None


class Db:
    def __init__(self, mysql_bin, user, password, database):
        self.mysql_bin, self.user, self.password, self.database = mysql_bin, user, password, database

    def run(self, statements, database=None):
        env = dict(os.environ)
        if self.password:
            env["MYSQL_PWD"] = self.password
        sql = ";\n".join(statements) + ";"
        cmd = [self.mysql_bin, "-u", self.user, "-h", "127.0.0.1", "--default-character-set=utf8mb4"]
        if database or self.database:
            cmd.append(database or self.database)
        cmd += ["-N", "-B", "-e", sql]
        proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", env=env)
        if proc.returncode != 0:
            raise SystemExit("SQL 执行失败：\n%s" % proc.stderr.strip())
        return [line.split("\t") for line in proc.stdout.strip().splitlines() if line]

    def exists(self):
        # 借 information_schema 探活：目标库不存在时，连上去就会报 1049，
        # 所以必须用一个「一定存在」的库来查 schemata
        rows = self.run(["SELECT SCHEMA_NAME FROM information_schema.schemata "
                         "WHERE SCHEMA_NAME = '%s'" % self.database], database="information_schema")
        return bool(rows)

    def scalar(self, sql):
        rows = self.run([sql])
        return rows[0][0] if rows else None

    def snapshot(self):
        return {t: int(self.scalar("SELECT COUNT(*) FROM %s" % t)) for t in BUSINESS_TABLES}

    def other_users(self):
        return int(self.scalar("SELECT COUNT(*) FROM sys_user WHERE username <> 'admin'"))


def init_database(db):
    """建库 + 灌引导数据（schema.sql 结构 + data.sql 权限矩阵），然后由调用方重启后端指向它。

    为什么不能直接 `mysql 新库名 < docs/sql/schema.sql`：
    那两个脚本里**写死了 easy_stock**（schema.sql 的 DROP/CREATE/USE、data.sql 第 15 行的 USE），
    命令行指定别的库时它们会静默去操作 easy_stock —— 轻则数据灌错地方，
    重则把 live 库整个 DROP 重建。所以这里先做库名替换，再交给 mysql 执行。
    """
    if db.database == "easy_stock":
        raise SystemExit(
            "--init 会先 DROP 再重建数据库，拒绝在默认库 easy_stock 上执行。\n"
            "请换一个库名，例如：--db easy_stock_fx --init")

    schema_path = os.path.join(ROOT, "docs", "sql", "schema.sql")
    data_path = os.path.join(ROOT, "docs", "sql", "data.sql")
    for path in (schema_path, data_path):
        if not os.path.isfile(path):
            raise SystemExit("找不到 %s" % path)

    def load(path):
        with open(path, encoding="utf-8") as f:
            text = f.read()
        # 只替换库名出现的三种固定写法，避免误伤正文里的表名/注释
        # （data.sql 头部注释里还有一处 easy_stock 字样，属注释，不影响执行）
        text = text.replace("DROP DATABASE IF EXISTS easy_stock;", "DROP DATABASE IF EXISTS %s;" % db.database)
        text = text.replace("CREATE DATABASE easy_stock DEFAULT", "CREATE DATABASE %s DEFAULT" % db.database)
        text = text.replace("USE easy_stock;", "USE %s;" % db.database)
        return text

    for path, name in ((schema_path, "schema"), (data_path, "data")):
        with tempfile.NamedTemporaryFile("w", suffix=".sql", delete=False, encoding="utf-8") as f:
            tmp = f.name
            f.write(load(path))
        try:
            env = dict(os.environ)
            if db.password:
                env["MYSQL_PWD"] = db.password
            cmd = [db.mysql_bin, "-u", db.user, "-h", "127.0.0.1", "--default-character-set=utf8mb4"]
            # schema.sql 自带 CREATE DATABASE + USE，不需要指定库；
            # data.sql 依赖「调用方指定库」（脚本头部注释就是这么写的），必须显式传库名，
            # 否则第一句 DELETE 就会报 1046 No database selected。
            if name == "data":
                cmd.append(db.database)
            with open(tmp, encoding="utf-8") as stdin:
                proc = subprocess.run(cmd, stdin=stdin, capture_output=True, text=True,
                                      encoding="utf-8", env=env)
            if proc.returncode != 0:
                raise SystemExit("导入 %s.sql 失败：\n%s" % (name, proc.stderr.strip()))
        finally:
            os.remove(tmp)


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(description="存易通演示数据 fixture（可重复执行）")
    parser.add_argument("--base-url", default="http://127.0.0.1:8080/api", help="后端地址，默认 8080")
    parser.add_argument("--db", default="easy_stock", help="目标数据库名，默认 easy_stock")
    parser.add_argument("--mysql", default=None, help="mysql 客户端路径，默认自动探测")
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-password", default=None, help="缺省读 MYSQL_PWD 或 application-local.yml")
    parser.add_argument("--admin-password", default="123456", help="admin 口令，默认与项目文档一致")
    parser.add_argument("--keep", action="store_true", help="保留现有数据（库非空则直接退出）")
    parser.add_argument("--dry-run", action="store_true", help="只打印将要清空什么，不写入任何数据")
    parser.add_argument("--init", action="store_true",
                        help="只建库 + 灌引导数据（schema/data），提示重启后端后退出；不会连 API")
    parser.add_argument("--json", action="store_true", help="末尾额外输出 JSON 摘要")
    args = parser.parse_args()

    password = args.mysql_password or os.environ.get("MYSQL_PWD") or read_local_password()
    db = Db(find_mysql(args.mysql), args.mysql_user, password, args.db)
    api = Api(args.base_url)
    summary = {"baseUrl": args.base_url, "database": args.db}

    if args.init:
        print("=" * 72)
        print("存易通 fixture · 建库模式（--init）")
        print("  目标库  : %s（mysql=%s）" % (args.db, db.mysql_bin))
        print("=" * 72)
        init_database(db)
        tables = db.scalar("SELECT COUNT(*) FROM information_schema.tables "
                           "WHERE table_schema = '%s'" % args.db)
        perms = db.scalar("SELECT COUNT(*) FROM sys_permission")
        print("建库完成：%s 张表、%s 条权限。该库还没有 admin 账号（由后端启动时创建）。" % (tables, perms))
        print()
        print("下一步（两步都做完，fixture 才可用）：")
        print("  1) 让后端连到该库并启动：")
        print("     mvn -o spring-boot:run \"-Dspring-boot.run.arguments=--server.port=8081 "
              "--spring.datasource.url=jdbc:mysql://localhost:3306/%s"
              "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
              "&useSSL=false&allowPublicKeyRetrieval=true\"" % args.db)
        print("  2) 重新执行本脚本（不带 --init）灌演示数据：")
        print("     python scripts/seed-demo-data.py --base-url %s --db %s"
              % ("http://127.0.0.1:8081/api" if args.base_url.endswith("8080/api") else args.base_url, args.db))
        print("=" * 72)
        return

    if not db.exists():
        raise SystemExit(
            "数据库 %s 不存在。\n"
            "  想建一个隔离库：python scripts/seed-demo-data.py --db %s --init（会提示重启后端）\n"
            "  想直接用现成的：去掉 --db，默认操作 easy_stock" % (args.db, args.db))

    print("=" * 72)
    print("存易通演示数据 fixture")
    print("  后端    : %s" % args.base_url)
    print("  数据库  : %s（mysql=%s）" % (args.db, db.mysql_bin))
    print("=" * 72)

    # ---------- 1. 前置检查：后端活着、admin 能登 ----------
    admin_token = api.login("admin", args.admin_password)
    print("[1/6] 后端连通，admin 登录成功")

    # ---------- 2. 清库 ----------
    before = db.snapshot()
    non_admin = db.other_users()
    dirty = sum(before.values()) + non_admin
    if args.dry_run:
        print("[2/6] --dry-run：将清空的表与行数")
        for table, count in before.items():
            print("        %-18s %d 行" % (table, count))
        print("        %-18s %d 行（admin 以外的账号）" % ("sys_user", non_admin))
        print("      （dry-run 结束，未写入任何数据）")
        return
    if args.keep and dirty > 0:
        raise SystemExit("库不是空的（共 %d 行），--keep 模式下拒绝继续。"
                         "先手动清理，或去掉 --keep 让脚本自动清到空基线。" % dirty)
    if dirty > 0:
        print("[2/6] 清到空基线：%d 张业务表共 %d 行，另删 %d 个非 admin 账号" % (len(before), sum(before.values()), non_admin))
        db.run(RESET_SQL)
    else:
        print("[2/6] 库已是空基线，跳过清理")
    left = db.snapshot()
    if sum(left.values()) != 0:
        raise SystemExit("清库后仍有残留：%s" % left)

    # ---------- 3. 账号（D16：制单人 ≠ 审核人，所以要两个非 admin 角色） ----------
    for username, real_name, role_id, password_ in (
            ("sale", "王销售", "3", "sale123"),      # SALES：开销售出库单
            ("store", "李仓管", "2", "keep123")):    # WAREHOUSE：审核出库单、开入库单
        api.ok("POST", "/users", admin_token,
               {"username": username, "password": password_, "realName": real_name,
                "roleId": role_id, "status": 1})
    sale = api.login("sale", "sale123")
    store = api.login("store", "keep123")
    print("[3/6] 账号就绪：admin(ADMIN) / store(WAREHOUSE) / sale(SALES)，口令分别为 "
          "%s / keep123 / sale123" % args.admin_password)

    # ---------- 4. 基础档案 ----------
    category_id = api.ok("POST", "/categories", admin_token,
                         {"parentId": "0", "categoryCode": "C001", "categoryName": "办公用纸",
                          "sort": 1, "status": 1})
    supplier_id = api.ok("POST", "/suppliers", admin_token,
                         {"supplierCode": "S001", "supplierName": "成都纸业有限公司",
                          "contact": "张三", "phone": "02888880000", "status": 1})
    customer_id = api.ok("POST", "/customers", sale,
                         {"customerCode": "K001", "customerName": "四川智汇科技有限公司",
                          "contact": "李四", "phone": "02866660000", "level": 1, "status": 1})
    product_id = api.ok("POST", "/products", admin_token,
                        {"productCode": "P001", "productName": "A4 复印纸 70g", "categoryId": str(category_id),
                         "spec": "A4/70g/500张", "unit": "箱", "purchasePrice": 18.00, "salePrice": 26.00,
                         "minStock": 20, "maxStock": 1000, "status": 1})
    print("[4/6] 基础档案就绪：分类=%s 供应商=%s 客户=%s 商品=%s（A4 复印纸 70g / 箱 / 售价 26.00）"
          % (category_id, supplier_id, customer_id, product_id))

    # ---------- 5. 单据 ----------
    def inbound(lines):
        body = {"orderDate": TODAY, "supplierId": str(supplier_id), "discountAmount": 0,
                "items": [{"productId": str(product_id), "quantity": q, "unitPrice": p} for q, p in lines]}
        oid = api.ok("POST", "/inbound-orders", store, body)      # 仓管制单
        api.ok("POST", "/inbound-orders/%s/submit" % oid, store)  # 仓管提交（inbound:submit）
        return oid

    def outbound(lines):
        body = {"orderDate": TODAY, "customerId": str(customer_id), "discountAmount": 0,
                "items": [{"productId": str(product_id), "quantity": q, "unitPrice": p} for q, p in lines]}
        oid = api.ok("POST", "/outbound-orders", sale, body)      # 销售制单
        api.ok("POST", "/outbound-orders/%s/submit" % oid, sale)  # 销售提交（outbound:submit）
        return oid

    in1 = inbound([(100, 18.00)])
    api.ok("POST", "/inbound-orders/%s/audit" % in1, admin_token, {"pass": True})   # 管理员审核
    in2 = inbound([(100, 20.00)])
    api.ok("POST", "/inbound-orders/%s/audit" % in2, admin_token, {"pass": True})

    # 出库 A：演示主链路，先制单提交；等盘点过账完成后再审核（M5 冲销就拿这张）
    out_done = outbound([(185, 26.00)])

    # 出库 B：留在待审核，用来演示「库存不足 409」（13 出 50，缺口 37）
    out_pending = outbound([(50, 26.00)])

    # 出库 C：草稿，同一商品两行 → 演示 items=2 但 itemCount=1
    out_draft = api.ok("POST", "/outbound-orders", sale,
                       {"orderDate": TODAY, "customerId": str(customer_id), "discountAmount": 0,
                        "items": [{"productId": str(product_id), "quantity": 5, "unitPrice": 26.00},
                                  {"productId": str(product_id), "quantity": 9, "unitPrice": 27.00}]})

    # 盘点：实盘 198（账面 200，盘亏 2）。D13 验收点：均价必须仍是 19.0000。
    # 盘点单特意建在出库草稿之后（id=6），但【过账】放在出库 A 审核之前：
    # 这样单据 id 1–5 与既有文档/UI 用例完全一致，流水顺序仍是 0→100→200→198→13。
    stocktake_id = api.ok("POST", "/stocktakes", store, {"remark": "月末全盘（演示盘亏 2）"})
    detail = api.ok("GET", "/stocktakes/%s" % stocktake_id, admin_token)
    actual_lines = [{"id": str(row["id"]), "quantity": 198} for row in detail["items"]]
    if not actual_lines:
        raise SystemExit("盘点单没有生成明细，fixture 中止")
    api.ok("PUT", "/stocktakes/%s" % stocktake_id, store, {"items": actual_lines})
    api.ok("POST", "/stocktakes/%s/submit" % stocktake_id, store)
    api.ok("POST", "/stocktakes/%s/audit" % stocktake_id, admin_token,
           {"pass": True, "remark": "确认盘亏 2 箱"})

    # 盘点完成后才审核出库 A：13 = 198 − 185
    api.ok("POST", "/outbound-orders/%s/audit" % out_done, store, {"pass": True})    # 仓管审核
    print("[5/6] 单据就绪：入库 ×2（已审核）、盘点 ×1（盘亏 2，已完成）、出库 ×3（已完成 / 待审核 / 草稿）")

    # ---------- 6. 事实核对（每一笔都以库里/接口里的真实值说话） ----------
    detail_done = api.ok("GET", "/outbound-orders/%s" % out_done, admin_token)
    raw_done = api.raw("/outbound-orders/%s" % out_done, admin_token)

    def wire(name):
        m = re.search(r'"%s":(-?[0-9.]+|null)' % re.escape(name), raw_done)
        return m.group(1) if m else "<缺失>"

    stock = db.run(["SELECT quantity, avg_cost, total_amount FROM inv_stock WHERE product_id = %s" % product_id])[0]
    sum_gap = db.scalar("""SELECT COUNT(*) FROM (
                             SELECT s.product_id FROM inv_stock s
                             LEFT JOIN (SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) t
                                    ON t.product_id = s.product_id
                              WHERE s.total_amount <> COALESCE(t.amt, 0)) x""")
    identity_gap = db.scalar("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity * avg_cost, 4) <> total_amount")
    txns = db.run(["SELECT biz_type, quantity, amount, before_quantity, after_quantity "
                   "FROM inv_transaction ORDER BY id"])
    loss_rows = [row for row in txns if row[0] == "STOCKTAKE_LOSS"]

    print("[6/6] 事实核对（金额取自原始 JSON，两位/四位形态就是前端拿到的样子）")
    print("      库存            : %s / 均价 %s / 总值 %s" % (stock[0], stock[1], stock[2]))
    print("      盘点流水        : %d 条 STOCKTAKE_LOSS，quantity=%s，amount=%s（均价不重算，D13）"
          % (len(loss_rows), loss_rows[0][1] if loss_rows else "<缺失>",
             loss_rows[0][2] if loss_rows else "<缺失>"))
    print("      流水总数        : %d 条" % len(txns))
    print("      出库A 金额      : totalAmount=%s  costAmount=%s  grossProfit=%s"
          % (wire("totalAmount"), wire("costAmount"), wire("grossProfit")))
    print("      明细 unitCost   : %s（4 位，审核那一刻的均价快照）" % wire("unitCost"))
    print("      恒等式自检      : SUM(amount)≠total_amount 的 %s 行；quantity×avg_cost≠total_amount 的 %s 行"
          % (sum_gap, identity_gap))
    if (stock[0] != "13.000" or stock[1] != "19.0000" or stock[2] != "247.0000"
            or len(loss_rows) != 1 or int(sum_gap) != 0 or int(identity_gap) != 0
            or detail_done["grossProfit"] is None):
        raise SystemExit("结果与预期不符，请检查后端是否为本仓库当前代码。")

    summary.update({
        "accounts": {"admin": args.admin_password, "store": "keep123", "sale": "sale123"},
        "ids": {"categoryId": category_id, "supplierId": supplier_id,
                "customerId": customer_id, "productId": product_id},
        "orders": {
            "inbound1": {"id": in1, "type": "INBOUND", "status": 2, "desc": "100 @18.00"},
            "inbound2": {"id": in2, "type": "INBOUND", "status": 2, "desc": "100 @20.00"},
            "stocktakeDone": {"id": stocktake_id, "type": "STOCKTAKE", "status": 2,
                              "desc": "实盘 198（盘亏 2，均价仍 19.0000）"},
            "outboundDone": {"id": out_done, "type": "OUTBOUND", "status": 2,
                             "desc": "185 @26.00（可冲销，成本 3515.00 / 毛利 1295.00）"},
            "outboundPending": {"id": out_pending, "type": "OUTBOUND", "status": 1,
                                "desc": "50 @26.00（审核会 409：账面 13，缺口 37）"},
            "outboundDraft": {"id": out_draft, "type": "OUTBOUND", "status": 0,
                              "desc": "5 @26 + 9 @27（同商品两行：items=2 / itemCount=1）"},
        },
        "stock": {"quantity": stock[0], "avgCost": stock[1], "totalAmount": stock[2]},
        "consistency": {"sumAmountMismatchRows": int(sum_gap), "identityBrokenRows": int(identity_gap)},
    })

    print("-" * 72)
    print("单据 id 一览（联调直接拿这些 id 拼请求）：")
    for name, info in summary["orders"].items():
        print("  %-16s id=%-4s status=%s  %s" % (name, info["id"], info["status"], info["desc"]))
    print("-" * 72)
    print("现成的四个异常场景（直接抄）：")
    print("  · 超卖 409      : POST %s/outbound-orders/%s/audit  (store)  → 409「…当前账面库存 13 箱，本次出库 50 箱，缺口 37 箱」"
          % (args.base_url, out_pending))
    print("  · 越权 403      : POST %s/outbound-orders/%s/audit  (sale)   → 403「你没有该操作权限」"
          % (args.base_url, out_pending))
    print("  · 非草稿改单 409: PUT %s/outbound-orders/%s  (sale) → 409「单据当前状态为「已完成」，只有草稿可以修改」"
          % (args.base_url, out_done))
    print("  · 自审 409      : 用 admin 建一张出库单 → 提交 → 再用 admin 审 → 409「不能审核自己制单的单据」")
    print("=" * 72)

    if args.json:
        print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
