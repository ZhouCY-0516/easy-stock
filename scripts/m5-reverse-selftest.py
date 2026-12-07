#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M5 冲销自测（#36 入库冲销 / #44 出库冲销）。

设计原则
--------
1. **不含任何口令字面量**：管理员口令由命令行给（--admin-pass），
   其余账号口令运行时随机生成 —— 上一个 fixture 脚本就是因为把口令写死在文件里被安全层拦了。
2. **数值断言一律走 DB**：接口返回的金额是 BigDecimal 序列化结果，
   比较「4810.00」还是「4810.0」会让人怀疑服务端；直接读库拿字符串，逐位比对。
3. **每个场景用独立商品**：互不干扰，失败时能一眼定位是哪一步算歪。

用法
----
    python scripts/m5-reverse-selftest.py \
        --base-url http://127.0.0.1:8081 \
        --db easy_stock_m5 \
        --admin-pass <口令>

前置：服务已启动且指向 --db 指定的库；库是空的或只剩引导数据（脚本会自建商品/往来单位/账号）。
"""

import argparse
import json
import os
import re
import secrets
import subprocess
import sys
import urllib.error
import urllib.request

MYSQL_BIN = None
for cand in [
    "/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe",
    r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
    "/usr/bin/mysql",
]:
    if os.path.exists(cand):
        MYSQL_BIN = cand
        break
if MYSQL_BIN is None:
    MYSQL_BIN = "mysql"


# ----------------------------------------------------------------------------
# 基础设施
# ----------------------------------------------------------------------------

class Api:
    def __init__(self, base_url):
        self.base = base_url.rstrip("/")

    def call(self, method, path, body=None, token=None):
        data = None if body is None else json.dumps(body).encode("utf-8")
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header("Content-Type", "application/json")
        if token:
            req.add_header("Authorization", "Bearer " + token)
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:  # 本项目 HTTP 恒 200，理论上走不到
            return json.loads(e.read().decode("utf-8"))

    def get(self, path, token):
        return self.call("GET", path, None, token)

    def post(self, path, body, token):
        return self.call("POST", path, body, token)


class Db:
    def __init__(self, name, user, password):
        self.name = name
        self.user = user
        self.env = dict(os.environ, MYSQL_PWD=password)

    def rows(self, sql):
        out = subprocess.run(
            [MYSQL_BIN, "-u", self.user, "--batch", "--skip-column-names",
             "--default-character-set=utf8mb4", "-e", sql, self.name],
            env=self.env, capture_output=True,
        )
        if out.returncode != 0:
            raise RuntimeError("SQL 失败：%s\n%s" % (sql, out.stderr.decode("utf-8", "replace")))
        # Windows 上 mysql 客户端可能按本地代码页输出，统一容错解码，
        # 断言里出现的都是 ASCII 数字，中文只用于 audit_remark 比对
        text = out.stdout.decode("utf-8", "replace")
        return [line.split("\t") for line in text.strip().splitlines() if line]

    def row(self, sql):
        """单行查询。空结果重试一次 —— 观测到过 mysql 客户端偶发返回空输出
        （2 次，都紧跟在一次 4xx 回滚之后；同一 SQL 立刻重跑就能读到）。
        不静默：重试会打 warn，且若重试仍空则按「无数据」返回，让断言去暴露它。"""
        rows = self.rows(sql)
        if not rows:
            print("    [warn] 单行查询返回空，重试一次：%s" % sql.replace("\n", " ")[:90])
            rows = self.rows(sql)
        return rows[0] if rows else None

    def scalar(self, sql):
        r = self.row(sql)
        return r[0] if r else None

    def stock(self, product_id):
        """返回 (quantity, avg_cost, total_amount) 三个<b>字符串</b>，保留库里的原始位数。"""
        r = self.row("SELECT quantity, avg_cost, total_amount FROM inv_stock WHERE product_id = %d"
                     % int(product_id))
        return tuple(r) if r else (None, None, None)

    def reverse_txs(self, order_id):
        return self.rows(
            "SELECT quantity, amount, before_quantity, after_quantity, unit_cost, create_by "
            "FROM inv_transaction WHERE biz_order_id = %d AND biz_type = 'REVERSE' "
            "ORDER BY id" % int(order_id))

    def order_state(self, order_id):
        r = self.row("SELECT status, IFNULL(audit_by, '<NULL>') FROM biz_order WHERE id = %d"
                     % int(order_id))
        return tuple(r) if r else (None, None)

    def remark_matches(self, order_id, expected):
        """用 SQL 端比较，避开客户端编码差异（返回 '1' 即一致）。"""
        escaped = expected.replace("\\", "\\\\").replace("'", "''")
        return self.scalar("SELECT audit_remark = '%s' FROM biz_order WHERE id = %d"
                           % (escaped, int(order_id)))

    def remark_is_null(self, order_id):
        """冲销失败时 audit_remark 必须保持原样（审核通过时没填意见 → 应为 NULL）。"""
        return self.scalar("SELECT audit_remark IS NULL FROM biz_order WHERE id = %d"
                           % int(order_id))

    def exec_sql(self, sql):
        self.rows(sql)


def read_datasource_credentials(yml_path):
    """从 application-local.yml 读口令（用户名缺省 root，来自 application.yml），
    避免在脚本里写死任何口令。"""
    user, password = None, None
    with open(yml_path, encoding="utf-8") as fh:
        for line in fh:
            if user is None and re.match(r"\s*username:\s*\S+", line):
                user = line.split(":", 1)[1].strip()
            elif password is None and re.match(r"\s*password:\s*\S+", line):
                password = line.split(":", 1)[1].strip()
    if not password:
        raise RuntimeError("未能从 %s 解析出口令" % yml_path)
    return user or "root", password


# ----------------------------------------------------------------------------
# 断言收集
# ----------------------------------------------------------------------------

class Checker:
    def __init__(self):
        self.items = []

    def eq(self, name, actual, expected):
        ok = actual == expected
        self.items.append((ok, name, expected, actual))
        return ok

    def contains(self, name, haystack, needle):
        ok = haystack is not None and needle in haystack
        self.items.append((ok, name, "包含「%s」" % needle, haystack))
        return ok

    def report(self):
        print()
        print("=" * 100)
        print("%-4s %-52s %-30s %s" % ("", "断言", "期望", "实测"))
        print("-" * 100)
        failed = 0
        for ok, name, expected, actual in self.items:
            if not ok:
                failed += 1
            print("%-4s %-52s %-30s %s" % ("PASS" if ok else "FAIL", name, expected, actual))
        print("-" * 100)
        print("共 %d 条，通过 %d，失败 %d" % (len(self.items), len(self.items) - failed, failed))
        return failed


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base-url", default="http://127.0.0.1:8081")
    ap.add_argument("--db", default="easy_stock_m5")
    ap.add_argument("--admin-pass", required=True)
    ap.add_argument("--yml", default="easy-stock-server/src/main/resources/application-local.yml")
    args = ap.parse_args()

    api = Api(args.base_url)
    db_user, db_pass = read_datasource_credentials(args.yml)
    db = Db(args.db, db_user, db_pass)
    ck = Checker()

    suffix = secrets.token_hex(2)
    store_pass = "T" + secrets.token_hex(8)
    sale_pass = "T" + secrets.token_hex(8)

    # ---------------- 0. 登录 + 建账号 ----------------
    admin = api.post("/api/auth/login", {"username": "admin", "password": args.admin_pass}, None)
    assert admin["code"] == 0, "管理员登录失败：%s" % admin
    admin_token = admin["data"]["token"]
    admin_id = admin["data"]["userInfo"]["id"]
    print("[0] 管理员登录 OK，userId=%s" % admin_id)

    for uname, real, role_id, pwd in [("store" + suffix, "陈仓管", "2", store_pass),
                                      ("sale" + suffix, "刘销售", "3", sale_pass)]:
        r = api.post("/api/users", {
            "username": uname, "password": pwd, "realName": real,
            "roleId": role_id, "status": 1,
        }, admin_token)
        assert r["code"] == 0, "建账号 %s 失败：%s" % (uname, r)

    store_token = api.post("/api/auth/login",
                           {"username": "store" + suffix, "password": store_pass}, None)["data"]["token"]
    sale_token = api.post("/api/auth/login",
                          {"username": "sale" + suffix, "password": sale_pass}, None)["data"]["token"]
    print("[0] 仓管 / 销售账号已建并登录")

    # ---------------- 0.1 基础档案 ----------------
    cat = api.post("/api/categories",
                   {"parentId": "0", "categoryCode": "C" + suffix,
                    "categoryName": "M5测试分类", "sort": 1, "status": 1},
                   admin_token)
    assert cat["code"] == 0, cat
    cat_id = cat["data"]

    sup = api.post("/api/suppliers",
                   {"supplierCode": "S" + suffix, "supplierName": "M5测试供应商", "status": 1},
                   admin_token)
    assert sup["code"] == 0, sup
    sup_id = sup["data"]

    cus = api.post("/api/customers",
                   {"customerCode": "U" + suffix, "customerName": "M5测试客户", "level": 1, "status": 1},
                   admin_token)
    assert cus["code"] == 0, cus
    cus_id = cus["data"]

    products = {}
    for key, name in [("p1", "回空品"), ("p2", "期初品"), ("p3", "改动品"),
                      ("p4", "演示品"), ("p5", "金额坏品")]:
        r = api.post("/api/products", {
            "productCode": ("%s%s" % (key.upper(), suffix)), "productName": name + suffix,
            "categoryId": str(cat_id), "spec": "1箱", "unit": "箱",
            "purchasePrice": 10, "salePrice": 26, "minStock": 0, "status": 1,
        }, admin_token)
        assert r["code"] == 0, "建商品失败：%s" % r
        products[key] = str(r["data"])
    print("[0] 商品 id：%s" % products)

    # ---------------- 工具：建单 → 提交 → 审核 ----------------
    def inbound(product_id, qty, price, audited=True):
        r = api.post("/api/inbound-orders", {
            "orderDate": "2026-11-04", "supplierId": str(sup_id), "remark": None,
            "discountAmount": 0,
            "items": [{"productId": product_id, "quantity": qty, "unitPrice": price}],
        }, store_token)
        assert r["code"] == 0, "建入库单失败：%s" % r
        oid = r["data"]
        assert api.post("/api/inbound-orders/%s/submit" % oid, {}, store_token)["code"] == 0
        if audited:
            a = api.post("/api/inbound-orders/%s/audit" % oid, {"pass": True}, admin_token)
            assert a["code"] == 0, "审核入库单失败：%s" % a
        return str(oid)

    def outbound(product_id, qty, price):
        r = api.post("/api/outbound-orders", {
            "orderDate": "2026-11-04", "customerId": str(cus_id), "remark": None,
            "discountAmount": 0,
            "items": [{"productId": product_id, "quantity": qty, "unitPrice": price}],
        }, sale_token)
        assert r["code"] == 0, "建出库单失败：%s" % r
        oid = r["data"]
        assert api.post("/api/outbound-orders/%s/submit" % oid, {}, sale_token)["code"] == 0
        a = api.post("/api/outbound-orders/%s/audit" % oid, {"pass": True}, store_token)
        assert a["code"] == 0, "审核出库单失败：%s" % a
        return str(oid)

    # ========================================================================
    # 场景 ①：库存回空
    # ========================================================================
    print("[1] 场景① 库存回空：入库 100@10 → 冲销")
    o1 = inbound(products["p1"], 100, 10)
    ck.eq("① 审核后 Q", db.stock(products["p1"])[0], "100.000")
    r = api.post("/api/inbound-orders/%s/reverse" % o1, {"reason": "M5 场景① 回空"}, admin_token)
    ck.eq("① 冲销 code", r["code"], 0)
    s = db.stock(products["p1"])
    ck.eq("① 冲销后 quantity", s[0], "0.000")
    ck.eq("① 冲销后 avg_cost", s[1], "0.0000")
    ck.eq("① 冲销后 total_amount（不是 0.0001）", s[2], "0.0000")
    tx = db.reverse_txs(o1)
    ck.eq("① REVERSE 流水条数", len(tx), 1)
    if tx:
        ck.eq("① 流水 quantity（带符号）", tx[0][0], "-100.000")
        ck.eq("① 流水 amount", tx[0][1], "-1000.0000")
        ck.eq("① 流水 before_quantity", tx[0][2], "100.000")
        ck.eq("① 流水 after_quantity", tx[0][3], "0.000")
        ck.eq("① 流水 create_by（=冲销人 admin）", tx[0][5], admin_id)
    st = db.order_state(o1)
    ck.eq("① 单据状态 2→3", st[0], "3")
    ck.eq("① audit_remark 被 reason 覆盖", db.remark_matches(o1, "M5 场景① 回空"), "1")
    ck.eq("① audit_by 仍是原审核人", st[1], admin_id)

    # ========================================================================
    # 场景 ②：回到期初（除不尽，暴露 4 位精度）
    # ========================================================================
    print("[2] 场景② 回到期初：期初 50@8 → 入库 100@10 → 冲销第二张")
    inbound(products["p2"], 50, 8)
    o2 = inbound(products["p2"], 100, 10)
    s = db.stock(products["p2"])
    ck.eq("② 审核后 quantity", s[0], "150.000")
    ck.eq("② 审核后 avg_cost", s[1], "9.3333")
    ck.eq("② 审核后 total_amount", s[2], "1399.9950")
    r = api.post("/api/inbound-orders/%s/reverse" % o2, {"reason": "M5 场景② 回期初"}, admin_token)
    ck.eq("② 冲销 code", r["code"], 0)
    s = db.stock(products["p2"])
    ck.eq("② 冲销后 quantity", s[0], "50.000")
    ck.eq("② 冲销后 avg_cost", s[1], "7.9999")
    ck.eq("② 冲销后 total_amount", s[2], "399.9950")

    # ========================================================================
    # 场景 ③：期间被改动过 → BR-RV-07
    # ========================================================================
    print("[3] 场景③ 期间被改动：入库 100@10 → 入库 50@12 → 冲销第一张")
    o3a = inbound(products["p3"], 100, 10)
    inbound(products["p3"], 50, 12)
    before3 = db.stock(products["p3"])
    ck.eq("③ 冲销前 quantity", before3[0], "150.000")
    r = api.post("/api/inbound-orders/%s/reverse" % o3a, {"reason": "M5 场景③"}, admin_token)
    ck.eq("③ code", r["code"], 409)
    ck.eq("③ 文案（BR-RV-07 逐字）", r["message"],
          "单据数据异常，冲销已终止，请联系管理员核查（差异 50.0000）")
    ck.eq("③ 库存保持 150（未被冲销）", db.stock(products["p3"])[0], "150.000")
    ck.eq("③ 无 REVERSE 流水", len(db.reverse_txs(o3a)), 0)
    ck.eq("③ 原单仍 status=2", db.order_state(o3a)[0], "2")
    ck.eq("③ audit_remark 未被写进 reason（回滚彻底）", db.remark_is_null(o3a), "1")

    # ========================================================================
    # 场景 ⑤′ / ⑤：演示
    # ========================================================================
    print("[4] 场景⑤′ 演示拦截：200 库存 → 出库 187 → 库存 13 → 冲销 100 箱入库单")
    o4a = inbound(products["p4"], 100, 18)
    inbound(products["p4"], 100, 20)
    s = db.stock(products["p4"])
    ck.eq("⑤ 两次入库后 quantity", s[0], "200.000")
    ck.eq("⑤ 两次入库后 avg_cost", s[1], "19.0000")
    ck.eq("⑤ 两次入库后 total_amount", s[2], "3800.0000")
    o4c = outbound(products["p4"], 187, 26)
    s = db.stock(products["p4"])
    ck.eq("⑤′ 出库后 quantity", s[0], "13.000")
    ck.eq("⑤′ 出库后 avg_cost（出库不改均价）", s[1], "19.0000")
    ck.eq("⑤′ 出库后 total_amount", s[2], "247.0000")
    r = api.post("/api/inbound-orders/%s/reverse" % o4a, {"reason": "M5 场景⑤′"}, admin_token)
    ck.eq("⑤′ code", r["code"], 409)
    ck.eq("⑤′ 文案（BR-RV-03 逐字）", r["message"],
          "冲销将导致库存为负，请先处理相关出库单据")
    ck.eq("⑤′ 库存仍 13", db.stock(products["p4"])[0], "13.000")
    ck.eq("⑤′ 无 REVERSE 流水", len(db.reverse_txs(o4a)), 0)
    ck.eq("⑤′ 原单仍 status=2", db.order_state(o4a)[0], "2")
    ck.eq("⑤′ audit_remark 未被写进 reason（回滚彻底）", db.remark_is_null(o4a), "1")
    print("    [debug] ⑤′ 冲销的入库单 id=%s，状态=%s" % (o4a, db.order_state(o4a)))

    print("[5] 场景⑤ 冲销出库单：13 + 187 → 200")
    r = api.post("/api/outbound-orders/%s/reverse" % o4c, {"reason": "M5 场景⑤ 冲销出库"}, admin_token)
    ck.eq("⑤ 冲销 code", r["code"], 0)
    s = db.stock(products["p4"])
    ck.eq("⑤ 冲销后 quantity", s[0], "200.000")
    ck.eq("⑤ 冲销后 avg_cost（不重算）", s[1], "19.0000")
    ck.eq("⑤ 冲销后 total_amount", s[2], "3800.0000")
    tx = db.reverse_txs(o4c)
    ck.eq("⑤ REVERSE 流水条数", len(tx), 1)
    if tx:
        ck.eq("⑤ 流水 quantity（+187）", tx[0][0], "187.000")
        # 200×19 − 13×19 = 3800 − 247 = 3553；185 箱那组才是 3515（演示脚本的数字，别混）
        ck.eq("⑤ 流水 amount（+3553）", tx[0][1], "3553.0000")
        ck.eq("⑤ 流水 before_quantity", tx[0][2], "13.000")
        ck.eq("⑤ 流水 after_quantity", tx[0][3], "200.000")
        ck.eq("⑤ 流水 unit_cost（= 均价快照）", tx[0][4], "19.0000")
    ck.eq("⑤ 出库单状态 2→3", db.order_state(o4c)[0], "3")

    # ========================================================================
    # 场景 ④（补充）：金额层面失真 → remainder 超容差为负，必须 409 而不是夹 0
    # ========================================================================
    print("[5.5] 场景④ 金额层面失真：人为把 total_amount 改小，制造 remainder < −TOL")
    inbound(products["p5"], 50, 10)        # 期初：Q=50 / C=10.0000 / T=500.0000
    o5 = inbound(products["p5"], 100, 10)  # 再加 100：Q=150 / C=10.0000 / T=1500.0000
    ck.eq("④ 审核后 total_amount", db.stock(products["p5"])[2], "1500.0000")
    # 故意制造「库层面数据损坏」：只改金额不改数量（模拟历史迁移或人工改库）。
    # 注意必须让 Q_B > 0（否则走不到除法、也就走不到这条校验），
    # 同时 ③ 的数量比对要能通过（Q_A=50、Q_B=50），这样才隔离出 ④ 的金额差额检查。
    db.exec_sql("UPDATE inv_stock SET total_amount = 100.0000 WHERE product_id = %s"
                % products["p5"])
    r = api.post("/api/inbound-orders/%s/reverse" % o5, {"reason": "M5 场景④"}, admin_token)
    ck.eq("④ code", r["code"], 409)
    ck.eq("④ 文案（金额差额 900.0000）", r["message"],
          "单据数据异常，冲销已终止，请联系管理员核查（差异 900.0000）")
    ck.eq("④ 无 REVERSE 流水", len(db.reverse_txs(o5)), 0)
    ck.eq("④ 原单仍 status=2", db.order_state(o5)[0], "2")
    ck.eq("④ audit_remark 未被写进 reason", db.remark_is_null(o5), "1")
    # 还原被故意改坏的值，否则末尾的全表恒等式检查会误报
    db.exec_sql("UPDATE inv_stock SET total_amount = 1500.0000 WHERE product_id = %s"
                % products["p5"])
    ck.eq("④ 还原后 total_amount", db.stock(products["p5"])[2], "1500.0000")

    # ========================================================================
    # 附加：幂等 / 跨类型 / 权限 / 400
    # ========================================================================
    print("[6] 附加断言")
    r = api.post("/api/outbound-orders/%s/reverse" % o4c, {"reason": "重复冲销"}, admin_token)
    ck.eq("重复冲销 code", r["code"], 409)
    ck.contains("重复冲销文案点明当前状态", r["message"], "已冲销")
    ck.eq("重复冲销未产生第二条流水", len(db.reverse_txs(o4c)), 1)
    ck.eq("重复冲销后库存仍 200", db.stock(products["p4"])[0], "200.000")

    r = api.post("/api/inbound-orders/%s/reverse" % o4c, {"reason": "跨类型"}, admin_token)
    ck.eq("跨类型（出库单 id 打入库冲销）code", r["code"], 404)
    ck.eq("跨类型文案", r["message"], "入库单不存在或已被删除")

    r = api.post("/api/inbound-orders/%s/reverse" % o3a, {"reason": "x"}, sale_token)
    ck.eq("SALES 冲销入库 code", r["code"], 403)
    r = api.post("/api/outbound-orders/%s/reverse" % o4c, {"reason": "x"}, sale_token)
    ck.eq("SALES 冲销出库 code", r["code"], 403)
    r = api.post("/api/inbound-orders/%s/reverse" % o3a, {"reason": "x"}, store_token)
    ck.eq("WAREHOUSE 冲销入库 code（无 reverse 权）", r["code"], 403)

    r = api.post("/api/inbound-orders/%s/reverse" % o3a, {}, admin_token)
    ck.eq("reason 缺失 code", r["code"], 400)
    ck.eq("reason 缺失文案", r["message"], "reason 请填写冲销原因")
    r = api.post("/api/inbound-orders/%s/reverse" % o3a, {"reason": "长" * 256}, admin_token)
    ck.eq("reason 超 255 code", r["code"], 400)
    ck.eq("reason 超 255 文案", r["message"], "reason 长度不能超过 255")

    # ========================================================================
    # 恒等式（全表）
    # ========================================================================
    gap1 = db.scalar("""SELECT COUNT(*) FROM (
                          SELECT s.product_id FROM inv_stock s
                          LEFT JOIN (SELECT product_id, SUM(amount) amt FROM inv_transaction
                                     GROUP BY product_id) t ON t.product_id = s.product_id
                          WHERE s.total_amount <> COALESCE(t.amt, 0)) x""")
    gap2 = db.scalar("SELECT COUNT(*) FROM inv_stock "
                     "WHERE ROUND(quantity * avg_cost, 4) <> total_amount")
    ck.eq("恒等式 SUM(amount) == total_amount 违例行数", gap1, "0")
    ck.eq("恒等式 quantity × avg_cost == total_amount 违例行数", gap2, "0")

    failed = ck.report()
    print("\n测试商品 id（留在库里供人工核查）：%s" % products)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
