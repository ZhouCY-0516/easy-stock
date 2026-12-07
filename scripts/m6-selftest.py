#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M6 后端自测：13 个接口 + D13 盘盈 + 权限 + 缺口 7 + 幂等 + 盘亏负库存闸门。

前置：后端 8080 已启动，fixture 已按「盘亏 2」版本重灌（库存 13 / 19.0000 / 247.0000）。
说明：本脚本会**写**库存、预警与单据，跑完必须重灌一次 fixture 恢复基线。
      口令不写进脚本：admin 口令由 --admin-pass 传入；DB 口令从 application-local.yml 读。
"""
import argparse
import json
import os
import re
import subprocess
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"

PASS = 0
FAIL = 0


def check(name, actual, expected):
    global PASS, FAIL
    if actual == expected:
        PASS += 1
        print("  [PASS] %-58s %s" % (name, actual))
    else:
        FAIL += 1
        print("  [FAIL] %-58s 期望=%r 实际=%r" % (name, expected, actual))


def truth(name, value, detail=""):
    check(name + ((" — " + detail) if detail else ""), bool(value), True)


def three_amounts(db, order_id, item_id, biz_type):
    """单据头差异额 / 明细差异额 / 流水金额 —— 三处必须同源（回归用）。"""
    head = db.one("SELECT total_amount FROM biz_order WHERE id = %s" % order_id)[0]
    item = db.one("SELECT amount FROM biz_order_item WHERE id = %s" % item_id)[0]
    txn = db.one("SELECT amount FROM inv_transaction WHERE biz_order_id = %s "
                 "AND biz_type = '%s'" % (order_id, biz_type))[0]
    return [float(head), float(item), float(txn)]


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

    def raw(self, path, token):
        req = urllib.request.Request(self.base + path, headers={"Authorization": "Bearer " + token})
        with self.opener.open(req, timeout=30) as resp:
            return resp.read().decode("utf-8")

    def login(self, username, password):
        return self.ok("POST", "/auth/login", body={"username": username, "password": password})["token"]


class Db:
    def __init__(self, password):
        env = dict(os.environ)
        env["MYSQL_PWD"] = password
        self.env = env

    def run(self, sql, tries=3):
        for i in range(tries):
            p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                                "--default-character-set=utf8mb4", "easy_stock", "-N", "-B", "-e", sql],
                               capture_output=True, text=True, encoding="utf-8", env=self.env)
            if p.returncode != 0:
                raise SystemExit(p.stderr)
            out = p.stdout.strip()
            if out:
                return [line.split("\t") for line in out.splitlines()]
            print("[warn] 空返回，重试 %d：%s" % (i + 1, sql[:60]))
        raise SystemExit("连续空返回：" + sql)

    def one(self, sql):
        return self.run(sql)[0]


def main():
    global PASS, FAIL
    parser = argparse.ArgumentParser()
    parser.add_argument("--admin-pass", required=True)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080/api")
    args = parser.parse_args()

    with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                           "application-local.yml"), encoding="utf-8") as f:
        db_pass = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
    api = Api(args.base_url)
    db = Db(db_pass)

    admin = api.login("admin", args.admin_pass)
    store = api.login("store", "keep123")
    sale = api.login("sale", "sale123")

    print("\n=== A. 基线只读（fixture：13 / 19.0000 / 247.0000）===")
    stocks = api.ok("GET", "/inventory/stocks?pageSize=50", admin)
    check("库存记录数", stocks["total"], 1)
    s0 = stocks["records"][0]
    check("#52 库存数量", str(s0["quantity"]), "13.0")
    check("#52 均价原样", str(s0["avgCost"]), "19.0")
    check("#52 总值原样", str(s0["totalAmount"]), "247.0")
    check("#52 阈值 minStock", str(s0["minStock"]), "20.0")
    check("#52 alertFlag 后端下发", s0["alertFlag"], "LOW")
    sale_stocks = api.ok("GET", "/inventory/stocks", sale)
    check("D45 SALES avgCost", sale_stocks["records"][0]["avgCost"], None)
    check("D45 SALES totalAmount", sale_stocks["records"][0]["totalAmount"], None)
    wh_stocks = api.ok("GET", "/inventory/stocks", store)
    truth("D45 WAREHOUSE 均价可见", wh_stocks["records"][0]["avgCost"] is not None)
    only = api.ok("GET", "/inventory/stocks?alertOnly=true", admin)
    check("#52 alertOnly 命中", only["total"], 1)

    txns = api.ok("GET", "/inventory/transactions?pageSize=50", admin)
    check("#53 流水总数", txns["total"], 4)
    loss = [t for t in txns["records"] if t["bizType"] == "STOCKTAKE_LOSS"]
    check("#53 STOCKTAKE_LOSS 条数", len(loss), 1)
    check("#53 盘亏数量有符号", str(loss[0]["quantity"]), "-2.0")
    check("#53 盘亏金额", str(loss[0]["amount"]), "-38.0")
    filtered = api.ok("GET", "/inventory/transactions?bizType=INBOUND,OUTBOUND", admin)
    check("#53 bizType 逗号多值", filtered["total"], 3)
    bad = api.call("GET", "/inventory/transactions?bizType=NOPE", admin)
    check("#53 非法 bizType 400", bad["code"], 400)
    sale_txn = api.call("GET", "/inventory/transactions", sale)
    check("SALES 无 transaction:view → 403", sale_txn["code"], 403)

    takes = api.ok("GET", "/stocktakes", admin)
    check("#45 盘点单列表条数", takes["total"], 1)
    check("#45 列表 items 为 null", takes["records"][0]["items"], None)
    check("D22 statusLabel", takes["records"][0]["statusLabel"], "已完成")
    detail = api.ok("GET", "/stocktakes/6", admin)
    check("#47 明细行数", len(detail["items"]), 1)
    check("#47 bookQuantity", str(detail["items"][0]["bookQuantity"]), "200.0")
    check("#47 quantity 实盘", str(detail["items"][0]["quantity"]), "198.0")
    check("#47 diffQuantity 差异", str(detail["items"][0]["diffQuantity"]), "-2.0")
    check("unit_price 保留参考进货价 18.00", str(detail["items"][0]["unitPrice"]), "18.0")
    check("单据头差异额 = -38（按均价，非 -36）", str(detail["totalAmount"]), "-38.0")
    check("明细差异额 = -38", str(detail["items"][0]["amount"]), "-38.0")
    raw_take = api.raw("/stocktakes/6", admin)
    truth("原始 JSON 金额形态 totalAmount:-38.00", '"totalAmount":-38.00' in raw_take)
    check("盘亏三处金额一致（单据头/明细/流水）",
          three_amounts(db, "6", "7", "STOCKTAKE_LOSS"), [-38.0, -38.0, -38.0])
    check("D48 盘点分类回显", str(detail["categoryId"]), "None")
    sale_takes = api.call("GET", "/stocktakes", sale)
    check("SALES 无 stocktake:list → 403", sale_takes["code"], 403)

    print("\n=== B. 预警扫描 + 缺口 7 + 处理幂等 ===")
    before = api.ok("GET", "/alerts", admin)
    check("扫描前预警数", before["total"], 0)
    scan = api.ok("POST", "/alerts/scan", admin)
    check("#56 扫描商品数", scan["scanned"], 1)
    check("#56 新增预警数", scan["added"], 1)
    alerts = api.ok("GET", "/alerts", admin)
    check("#54 预警总数", alerts["total"], 1)
    a0 = alerts["records"][0]
    check("预警类型", a0["alertType"], "LOW")
    check("触发库存", str(a0["currentQuantity"]), "13.0")
    check("阈值快照", str(a0["minStock"]), "20.0")
    check("缺口由后端下发 = 7", str(a0["diffQuantity"]), "7.0")
    again = api.ok("POST", "/alerts/scan", admin)
    check("重复扫描不新增（去重）", again["added"], 0)
    wh_scan = api.call("POST", "/alerts/scan", store)
    check("D50 WAREHOUSE scan → 403", wh_scan["code"], 403)
    alert_id = a0["id"]
    api.ok("POST", "/alerts/%s/handle" % alert_id, store, {"handleRemark": "已通知采购补货"})
    handled = api.ok("GET", "/alerts?status=1", admin)
    check("#55 处理后 status=1", handled["total"], 1)
    check("#55 处理人姓名", handled["records"][0]["handleByName"], "李仓管")
    repeat = api.call("POST", "/alerts/%s/handle" % alert_id, admin, {"handleRemark": "重复"})
    check("#55 重复处理 409", repeat["code"], 409)
    bad_handle = api.call("POST", "/alerts/%s/handle" % alert_id, admin, {})
    check("D61 风格：handleRemark 必填 400", bad_handle["code"], 400)

    print("\n=== C. Dashboard KPI 与角色裁剪 ===")
    dash = api.ok("GET", "/dashboard/summary", admin)
    check("今日销售额", str(dash["todaySalesAmount"]), "4810.0")
    check("今日已审核出库单数", dash["todayOrderCount"], 1)
    check("本月销售额", str(dash["monthSalesAmount"]), "4810.0")
    check("本月毛利", str(dash["monthProfit"]), "1295.0")
    check("库存总值", str(dash["stockTotalAmount"]), "247.0")
    check("未处理预警数（处理后归零）", dash["alertPendingCount"], 0)
    check("待审核单据数", dash["pendingAuditCount"], 1)
    check("近 7 日趋势长度", len(dash["trend"]), 7)
    check("趋势今日金额", str(dash["trend"][-1]["amount"]), "4810.0")
    check("TOP5 条数", len(dash["topProducts"]), 1)
    check("TOP5 商品名", dash["topProducts"][0]["productName"], "A4 复印纸 70g")
    check("待办卡片数", len(dash["todoList"]), 2)
    wh_dash = api.ok("GET", "/dashboard/summary", store)
    check("D10 WAREHOUSE monthProfit=null", wh_dash["monthProfit"], None)
    truth("D45 WAREHOUSE stockTotalAmount 有值", wh_dash["stockTotalAmount"] is not None)
    sale_dash = api.ok("GET", "/dashboard/summary", sale)
    check("D10 SALES monthProfit=null", sale_dash["monthProfit"], None)
    check("D45 SALES stockTotalAmount=null", sale_dash["stockTotalAmount"], None)

    print("\n=== D. 盘点草稿流程 + 盘盈不改均价（D13）===")
    pid = api.ok("POST", "/stocktakes", store, {"categoryId": "1", "remark": "selftest 盘盈"})
    detail2 = api.ok("GET", "/stocktakes/%s" % pid, store)
    check("按分类建单生成明细", len(detail2["items"]), 1)
    check("建单账面快照 = 当前 13", str(detail2["items"][0]["bookQuantity"]), "13.0")
    check("D48 categoryId 回显", str(detail2["categoryId"]), "1")
    row_id = detail2["items"][0]["id"]
    api.ok("PUT", "/stocktakes/%s" % pid, store, {"items": [{"id": row_id, "quantity": 15}]})
    after_save = api.ok("GET", "/stocktakes/%s" % pid, store)
    check("保存后差异 = +2", str(after_save["items"][0]["diffQuantity"]), "2.0")
    check("保存后单据头差异额 = +38（按均价）", str(after_save["totalAmount"]), "38.0")
    check("保存后明细差异额 = +38", str(after_save["items"][0]["amount"]), "38.0")
    api.ok("POST", "/stocktakes/%s/submit" % pid, store)
    again_save = api.call("PUT", "/stocktakes/%s" % pid, store,
                          {"items": [{"id": row_id, "quantity": 16}]})
    check("非草稿保存 409", again_save["code"], 409)
    again_submit = api.call("POST", "/stocktakes/%s/submit" % pid, store)
    check("重复提交 409（幂等）", again_submit["code"], 409)
    wh_audit = api.call("POST", "/stocktakes/%s/audit" % pid, store, {"pass": True})
    check("D19 WAREHOUSE 盘点审核 → 403", wh_audit["code"], 403)
    api.ok("POST", "/stocktakes/%s/audit" % pid, admin, {"pass": True, "remark": "确认盘盈"})
    stock_after = db.one("SELECT quantity, avg_cost, total_amount FROM inv_stock")[0:3]
    check("盘盈后数量 15", stock_after[0], "15.000")
    check("D13 盘盈均价逐位不变", stock_after[1], "19.0000")
    check("盘盈总值派生 285.0000", stock_after[2], "285.0000")
    profit_rows = db.run("SELECT quantity, amount FROM inv_transaction WHERE biz_type='STOCKTAKE_PROFIT'")
    check("盘盈流水 1 条", len(profit_rows), 1)
    check("盘盈流水 +2", profit_rows[0][0], "2.000")
    check("盘盈流水金额 +38", profit_rows[0][1], "38.0000")
    done_take = api.ok("GET", "/stocktakes/%s" % pid, admin)
    check("盘盈过账单据头差异额 +38", str(done_take["totalAmount"]), "38.0")
    check("盘盈过账明细差异额 +38", str(done_take["items"][0]["amount"]), "38.0")
    check("盘盈三处金额一致（单据头/明细/流水）",
          three_amounts(db, pid, row_id, "STOCKTAKE_PROFIT"), [38.0, 38.0, 38.0])
    dup_audit = api.call("POST", "/stocktakes/%s/audit" % pid, admin, {"pass": True})
    check("重复审核 409（幂等）", dup_audit["code"], 409)

    print("\n=== E. 盘亏负库存闸门（期间被出库拿走库存）===")
    pid2 = api.ok("POST", "/stocktakes", store, {"remark": "selftest 盘亏冲突"})
    d2 = api.ok("GET", "/stocktakes/%s" % pid2, admin)
    api.ok("PUT", "/stocktakes/%s" % pid2, store,
           {"items": [{"id": d2["items"][0]["id"], "quantity": 5}]})  # 账面 15 → 实盘 5，loss 10
    api.ok("POST", "/stocktakes/%s/submit" % pid2, store)
    oid = api.ok("POST", "/outbound-orders", sale,
                 {"orderDate": "2026-11-22", "customerId": "1", "discountAmount": 0,
                  "items": [{"productId": "1", "quantity": 10, "unitPrice": 26.00}]})
    api.ok("POST", "/outbound-orders/%s/submit" % oid, sale)
    api.ok("POST", "/outbound-orders/%s/audit" % oid, store, {"pass": True})
    stock_mid = db.one("SELECT quantity FROM inv_stock")[0]
    check("期间出库后库存 5", stock_mid, "5.000")
    conflict = api.call("POST", "/stocktakes/%s/audit" % pid2, admin, {"pass": True})
    check("盘亏超当前库存 → 409", conflict["code"], 409)
    check("409 文案逐字", conflict["message"],
          "商品【A4 复印纸 70g】账面数量已变化，实盘数小于当前库存，请重新盘点")
    check("冲突后库存未变", db.one("SELECT quantity FROM inv_stock")[0], "5.000")

    print("\n=== F. 驳回 / 逻辑删除 ===")
    pid3 = api.ok("POST", "/stocktakes", store, {"remark": "selftest 驳回"})
    d3 = api.ok("GET", "/stocktakes/%s" % pid3, admin)
    api.ok("PUT", "/stocktakes/%s" % pid3, store,
           {"items": [{"id": d3["items"][0]["id"], "quantity": 5}]})
    api.ok("POST", "/stocktakes/%s/submit" % pid3, store)
    no_remark = api.call("POST", "/stocktakes/%s/audit" % pid3, admin, {"pass": False})
    check("驳回缺 remark → 400", no_remark["code"], 400)
    api.ok("POST", "/stocktakes/%s/audit" % pid3, admin, {"pass": False, "remark": "重盘"})
    rejected = api.ok("GET", "/stocktakes/%s" % pid3, admin)
    check("驳回后回到草稿", rejected["status"], 0)
    api.ok("DELETE", "/stocktakes/%s" % pid3, store)
    deleted = api.call("GET", "/stocktakes/%s" % pid3, admin)
    check("逻辑删后详情 404", deleted["code"], 404)

    print("\n=== G. SQL 恒等式复核 ===")
    identity = db.one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity * avg_cost, 4) <> total_amount")[0]
    sum_gap = db.one("SELECT COUNT(*) FROM (SELECT s.product_id FROM inv_stock s LEFT JOIN "
                     "(SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) t "
                     "ON t.product_id = s.product_id "
                     "WHERE s.total_amount <> COALESCE(t.amt, 0)) x")[0]
    check("quantity×avg_cost 违规行", identity, "0")
    check("SUM(amount) 违规行", sum_gap, "0")

    print("\n" + "=" * 72)
    print("M6 自测结果：PASS=%d  FAIL=%d" % (PASS, FAIL))
    print("注意：本脚本写了库，收尾必须重灌 fixture 恢复「13 / 19.0000 / 247.0000」基线。")
    print("=" * 72)
    if FAIL:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
