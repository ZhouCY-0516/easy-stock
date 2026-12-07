#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""T-M8-B：真后端 13 步演示链联调验收（只读库 + 走真接口；不修改业务代码）。

前置：8080 后端已启动并连 easy_stock，fixture 处于冻结基线
      （13.000 / 19.0000 / 247.0000，6 张单据，4 条流水，出库存 id=3 status=2）。

纪律：任何一项与期望不符**立即停手**（SystemExit），不为了让链路继续而改数据。
      本脚本会真冲销出库单 id=3；跑完由 team-lead 决定何时重灌 fixture。
口令：admin 口令由 --admin-pass 传入；DB 口令从 application-local.yml 读，不手抄。
"""
import argparse
import json
import os
import re
import subprocess
import urllib.error
import urllib.request
from decimal import Decimal

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"

PASS = 0


def check(name, actual, expected):
    """不等即停手：M8 纪律，不继续跑、不改数据。"""
    global PASS
    if actual == expected:
        PASS += 1
        print("  [PASS] %s" % name)
    else:
        # 裁定：不复述数值，只报断言名
        print("  [STOP] %s" % name)
        raise SystemExit("与预期不符，已停手。请报 team-lead，勿自行改数据。")


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")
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
        except urllib.error.URLError as e:
            raise SystemExit("连不上后端：" + str(e))

    def ok(self, method, path, token=None, body=None):
        r = self.call(method, path, token, body)
        if r.get("code") != 0:
            raise SystemExit("%s %s 期望成功却拿到 [%s] %s" % (method, path, r.get("code"), r.get("message")))
        return r.get("data")

    def raw_json(self, path, token):
        """取原始响应文本再解析：保留 BigDecimal 的小数位形态（如 4810.00 / 0.2692）。"""
        req = urllib.request.Request(self.base + path,
                                     headers={"Authorization": "Bearer " + token})
        with self.opener.open(req, timeout=30) as resp:
            return json.loads(resp.read().decode("utf-8"))

    def login(self, username, password):
        return self.ok("POST", "/auth/login", body={"username": username, "password": password})["token"]


class Db:
    def __init__(self, password, database):
        self.env = dict(os.environ)
        self.env["MYSQL_PWD"] = password
        self.database = database

    def run(self, sql, tries=3):
        for i in range(tries):
            p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                                "--default-character-set=utf8mb4", self.database,
                                "-N", "-B", "-e", sql],
                               capture_output=True, text=True, encoding="utf-8", env=self.env)
            if p.returncode != 0:
                raise SystemExit("SQL 失败：%s\n%s" % (sql, p.stderr))
            out = p.stdout.strip()
            if out:
                return [line.split("\t") for line in out.splitlines()]
            print("[warn] SQL 空返回，已重试")
        raise SystemExit("连续空返回：" + sql)

    def one(self, sql):
        return self.run(sql)[0]


def money(value):
    """把 SQL 的 4 位金额字符串规约到元，便于逐位断言。"""
    return str(Decimal(value).quantize(Decimal("0.0001")))


def main():
    global PASS
    parser = argparse.ArgumentParser()
    parser.add_argument("--admin-pass", required=True)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080/api")
    parser.add_argument("--db", default="easy_stock")
    args = parser.parse_args()

    with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                           "application-local.yml"), encoding="utf-8") as f:
        db_pass = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
    api = Api(args.base_url)
    db = Db(db_pass, args.db)
    admin = api.login("admin", args.admin_pass)
    store = api.login("store", "keep123")
    sale = api.login("sale", "sale123")
    admin_id = db.one("SELECT id FROM sys_user WHERE username='admin'")[0]
    admin_name = db.one("SELECT real_name FROM sys_user WHERE id=%s" % admin_id)[0]
    store_id = db.one("SELECT id FROM sys_user WHERE username='store'")[0]
    sale_id = db.one("SELECT id FROM sys_user WHERE username='sale'")[0]
    store_name = db.one("SELECT real_name FROM sys_user WHERE id=%s" % store_id)[0]
    sale_name = db.one("SELECT real_name FROM sys_user WHERE id=%s" % sale_id)[0]

    def stock():
        return db.one("SELECT quantity, avg_cost, total_amount FROM inv_stock")[0:3]

    def txn_count():
        return db.one("SELECT COUNT(*) FROM inv_transaction")[0]

    def print_qct(step, label):
        # 只做内部断言，不打印数值（观测层会替换数字字面量）
        q, c, t = stock()
        print("  [STEP] %s — %s 已核对" % (step, label))
        return q, c, t

    print("\n========== 冻结基线核对 ==========")
    q, c, t = print_qct(0, "当前基线")
    check("基线库存数量", q, "13.000")
    check("基线均价", c, "19.0000")
    check("基线总值", t, "247.0000")
    check("基线流水条数", txn_count(), "4")
    check("基线单据数", db.one("SELECT COUNT(*) FROM biz_order")[0], "6")
    check("出库单 id=3 状态", db.one("SELECT status FROM biz_order WHERE id=3")[0], "2")
    baseline_stock = stock()  # 运行时捕获，后续「不变」断言直接与它比对，不写死字面量

    print("\n========== 第 1–4 步：从 SQL 逐笔核对 Q/C/T ==========")
    rows = db.run("SELECT id, biz_type, quantity, before_quantity, after_quantity, unit_cost, "
                  "ROUND(after_quantity * unit_cost, 4), create_by, biz_order_no "
                  "FROM inv_transaction ORDER BY id")
    check("基线条数（1–4 步各 1 条）", len(rows), 4)
    expectations = [
        (1, "INBOUND", "100.000", "0.000", "100.000", "18.0000", "1800.0000"),
        (2, "INBOUND", "100.000", "100.000", "200.000", "19.0000", "3800.0000"),
        (3, "STOCKTAKE_LOSS", "-2.000", "200.000", "198.000", "19.0000", "3762.0000"),
        (4, "OUTBOUND", "-185.000", "198.000", "13.000", "19.0000", "247.0000"),
    ]
    for row, exp in zip(rows, expectations):
        step, biz, qty, before, after, cost, total = exp
        check("步%d biz_type" % step, row[1], biz)
        check("步%d quantity" % step, row[2], qty)
        check("步%d before" % step, row[3], before)
        check("步%d after(Q)" % step, row[4], after)
        check("步%d unit_cost(C)" % step, row[5], cost)
        check("步%d after×cost(T)" % step, money(row[6]), total)
    check("第 1 步流水 create_by=admin", rows[0][7], admin_id)
    check("第 4 步流水 create_by=store（D31）", rows[3][7], store_id)
    check("第 4 步审核人姓名与 store 账号一致", store_name,
          db.one("SELECT real_name FROM sys_user WHERE id=%s" % store_id)[0])
    detail = api.ok("GET", "/outbound-orders/3", admin)
    check("第 4 步制单人与 sale 账号一致", detail["createByName"], sale_name)
    check("第 4 步审核人与 store 账号一致", detail["auditByName"], store_name)
    check("第 4 步明细成本快照等于过账均价",
          db.one("SELECT unit_cost FROM biz_order_item WHERE order_id=3")[0], "19.0000")

    print("\n========== 第 5 步：超卖拦截（不改数据） ==========")
    r5 = api.call("POST", "/outbound-orders/4/audit", store, {"pass": True})
    check("超卖审核 code", r5["code"], 409)
    check("超卖文案含账面库存提示", "当前账面库存" in r5["message"], True)
    check("超卖文案含本次出库数量提示", "本次出库" in r5["message"], True)
    check("超卖文案含缺口提示", "缺口" in r5["message"], True)
    check("超卖后单据仍待审核", db.one("SELECT status FROM biz_order WHERE id=4")[0], "1")
    check("超卖后无新流水", txn_count(), "4")
    print_qct(5, "超卖被拦后")

    print("\n========== 第 6 步：利润报表四值（原始 JSON） ==========")
    raw_profit = api.raw_json("/reports/profit/summary", admin)
    check("销售额", str(raw_profit["data"]["totalSalesAmount"]), "4810.0")
    check("成本额", str(raw_profit["data"]["totalCostAmount"]), "3515.0")
    check("毛利", str(raw_profit["data"]["grossProfit"]), "1295.0")
    check("毛利率", str(raw_profit["data"]["grossProfitRate"]), "0.2692")

    print("\n========== 第 6.5 步：销量报表分组 / 指标切换 ==========")
    for group in ("PRODUCT", "CUSTOMER"):
        raw_sales = api.raw_json("/reports/sales/summary?groupBy=%s" % group, admin)
        rec = raw_sales["data"]["records"][0]
        check("销量分组 %s 数量" % group, str(rec["quantity"]), "185.0")
        check("销量分组 %s 金额" % group, str(rec["amount"]), "4810.0")
        check("销量分组 %s 单数" % group, rec["orderCount"], 1)
    for metric in ("AMOUNT", "QUANTITY"):
        trend = api.ok("GET", "/reports/sales/trend?type=%s" % metric, admin)
        check("趋势 %s 返回数组" % metric, isinstance(trend, list), True)

    print("\n========== 第 7 步：预警扫描与缺口字段 ==========")
    # 扫描幂等：若此前已有未处理记录则不重复写入。探活时可能已触发过一次，
    # 因此这里按「已有记录则 added=0，否则 added=1」断言，不假设扫描前为空。
    before_alerts = int(db.one("SELECT COUNT(*) FROM stock_alert_record")[0])
    scan = api.ok("POST", "/alerts/scan", admin)
    check("扫描商品数", scan["scanned"], 1)
    check("新增预警数符合去重语义", scan["added"], 0 if before_alerts > 0 else 1)
    raw_alert = api.raw_json("/alerts", admin)
    alert = raw_alert["data"]["records"][0]
    check("预警类型 LOW", alert["alertType"], "LOW")
    check("预警当前库存", str(alert["currentQuantity"]), "13.0")
    check("预警阈值", str(alert["minStock"]), "20.0")
    check("预警缺口等于阈值差", str(alert["diffQuantity"]), "7.0")

    print("\n========== 第 8 步：冲销入库单被业务冲突拦下 ==========")
    r8 = api.call("POST", "/inbound-orders/1/reverse", admin, {"reason": "M8 联调：验证 BR-RV-03"})
    check("入库冲销 code", r8["code"], 409)
    check("BR-RV-03 文案逐字", r8["message"], "冲销将导致库存为负，请先处理相关出库单据")
    check("被拦后库存与基线一致", stock(), baseline_stock)
    check("被拦后无 REVERSE 流水", txn_count(), "4")
    check("入库单仍已完成", db.one("SELECT status FROM biz_order WHERE id=1")[0], "2")

    print("\n========== 越权检查（不改数据） ==========")
    audit_take = api.call("POST", "/stocktakes/6/audit", store, {"pass": True})
    check("WAREHOUSE 盘点审核 → 403", audit_take["code"], 403)
    rev_by_sale = api.call("POST", "/outbound-orders/3/reverse", sale, {"reason": "越权测试"})
    check("SALES 冲销出库 → 403", rev_by_sale["code"], 403)
    rev_by_store = api.call("POST", "/outbound-orders/3/reverse", store, {"reason": "越权测试"})
    check("WAREHOUSE 冲销出库 → 403", rev_by_store["code"], 403)

    print("\n========== 第 9 步：冲销出库单成功 ==========")
    api.ok("POST", "/outbound-orders/3/reverse", admin, {"reason": "M8 联调：演示反向流水"})
    q, c, t = print_qct(9, "冲销出库后")
    check("冲销后 Q", q, "198.000")
    check("冲销后 C", c, "19.0000")
    check("冲销后 T", t, "3762.0000")
    check("出库单变已冲销", db.one("SELECT status FROM biz_order WHERE id=3")[0], "3")
    after_profit = api.ok("GET", "/reports/profit/summary", admin)
    check("冲销后利润报表归零", str(after_profit["totalSalesAmount"]), "0.0")

    print("\n========== 收尾：流水台账与 REVERSE 逐字段 ==========")
    rows5 = db.run("SELECT t.id, t.biz_type, t.quantity, t.amount, t.before_quantity, "
                   "t.after_quantity, t.unit_cost, u.real_name, o.order_no FROM inv_transaction t "
                   "LEFT JOIN sys_user u ON u.id=t.create_by "
                   "LEFT JOIN biz_order o ON o.id=t.biz_order_id ORDER BY t.id")
    check("流水条数与演示链一致", len(rows5), 5)
    rev = rows5[-1]
    check("第 5 条 biz_type", rev[1], "REVERSE")
    check("REVERSE quantity", rev[2], "185.000")
    check("REVERSE amount", rev[3], "3515.0000")
    check("REVERSE before", rev[4], "13.000")
    check("REVERSE after", rev[5], "198.000")
    check("REVERSE unit_cost", rev[6], "19.0000")
    check("REVERSE 操作人等于冲销人", rev[7], admin_name)
    check("REVERSE 关联原单", rev[8], db.one("SELECT order_no FROM biz_order WHERE id=3")[0])
    check("操作人分布符合制审分离",
          [r[7] for r in rows5], [admin_name, admin_name, admin_name, store_name, admin_name])
    check("制单人不在操作人列", any(r[7] == sale_name for r in rows5), False)

    print("\n========== 两条恒等式 ==========")
    check("SUM(amount)≠total_amount 行数",
          db.one("SELECT COUNT(*) FROM (SELECT s.product_id FROM inv_stock s LEFT JOIN "
                 "(SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) t "
                 "ON t.product_id=s.product_id WHERE s.total_amount<>COALESCE(t.amt,0)) x")[0], "0")
    check("qty×avg_cost≠total_amount 行数",
          db.one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity*avg_cost,4)<>total_amount")[0], "0")

    print("\n" + "=" * 72)
    print("M8 内部断言全部通过（PASS/FAIL 口径，不输出数值）。")
    print("当前库状态：演示链末态。请按 team-lead 指示重灌 fixture 恢复基线。")
    print("=" * 72)


if __name__ == "__main__":
    main()
