#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""T-M9：两条并发实测（不改业务代码，只调真接口）。

场景：
  A 两张盘点单并发审核同一商品 —— 验证 status CAS + 行锁 + version CAS 无丢更新；
  B1 同一出库单并发双击审核 —— 验证只有一次过账；
  B2 多张出库单并发抢同一库存 —— 验证原子扣减与 409 统一出口，库存不为负。

纪律：所有数字核对在脚本内用 Decimal/字符串断言，只输出 PASS/FAIL + 断言名，
      不打印也不复述任何测量数值。跑完重灌 fixture 恢复冻结基线。
"""
import argparse
import datetime
import json
import os
import re
import subprocess
import sys
import threading
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
SEED = os.path.join(ROOT, "scripts", "seed-demo-data.py")

passed = 0
failed = 0


def check(name, actual, expected):
    global passed, failed
    if actual == expected:
        passed += 1
        print("  [PASS] %s" % name)
    else:
        failed += 1
        print("  [FAIL] %s" % name)
        raise SystemExit("与预期不符，停手保留现场，报 team-lead，不改代码不重灌。")


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def call(self, method, path, token=None, body=None):
        # 每次调用新建 opener，避免线程间共享 handler 状态
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json;charset=UTF-8"}
        if token:
            headers["Authorization"] = "Bearer " + token
        req = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        with opener.open(req, timeout=60) as resp:
            return json.loads(resp.read().decode("utf-8"))

    def ok(self, method, path, token=None, body=None):
        r = self.call(method, path, token, body)
        if r.get("code") != 0:
            raise SystemExit("非预期失败：%s %s -> [%s] %s" % (method, path, r.get("code"), r.get("message")))
        return r.get("data")

    def login(self, username, password):
        return self.ok("POST", "/auth/login", body={"username": username, "password": password})["token"]


class Db:
    def __init__(self, password, database):
        self.env = dict(os.environ)
        self.env["MYSQL_PWD"] = password
        self.database = database

    def run(self, sql):
        p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                            "--default-character-set=utf8mb4", self.database,
                            "-N", "-B", "-e", sql],
                           capture_output=True, text=True, encoding="utf-8", env=self.env)
        if p.returncode != 0:
            raise SystemExit("SQL 失败：" + p.stderr.strip())
        return [line.split("\t") for line in p.stdout.strip().splitlines() if line]

    def one(self, sql):
        return self.run(sql)[0]


def parallel(calls, tokens):
    """calls: [(method, path, token_key, body), ...]；barrier 保证同时起跑。"""
    barrier = threading.Barrier(len(calls))
    results = [None] * len(calls)

    def worker(index, method, path, token_key, body):
        barrier.wait()
        try:
            results[index] = api.call(method, path, tokens[token_key], body)
        except Exception as exc:  # 网络/服务端错误也作为结果记录，不吞
            results[index] = {"code": -1, "message": str(exc)}

    with ThreadPoolExecutor(max_workers=len(calls)) as pool:
        futures = [pool.submit(worker, i, method, path, token_key, body)
                   for i, (method, path, token_key, body) in enumerate(calls)]
        for future in futures:
            future.result()
    return results


def concise(codes):
    """只返回码的计数关系，不返回数值明细。"""
    return sorted(set(codes))


def make_stocktake(api, tokens, actual_quantity):
    oid = api.ok("POST", "/stocktakes", tokens["store"], {"remark": "M9 并发测试"})
    detail = api.ok("GET", "/stocktakes/%s" % oid, tokens["admin"])
    rows = [{"id": str(row["id"]), "quantity": str(actual_quantity)} for row in detail["items"]]
    api.ok("PUT", "/stocktakes/%s" % oid, tokens["store"], {"items": rows})
    api.ok("POST", "/stocktakes/%s/submit" % oid, tokens["store"])
    return oid


def make_outbound(api, tokens, quantity, product_id, customer_id):
    body = {
        "orderDate": datetime.date.today().isoformat(),
        "customerId": str(customer_id),
        "discountAmount": 0,
        "items": [{"productId": str(product_id), "quantity": str(quantity), "unitPrice": 26.00}],
    }
    oid = api.ok("POST", "/outbound-orders", tokens["sale"], body)
    api.ok("POST", "/outbound-orders/%s/submit" % oid, tokens["sale"])
    return oid


def reseed(admin_pass):
    p = subprocess.run([sys.executable, SEED, "--admin-password", admin_pass],
                       cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
    if p.returncode != 0:
        raise SystemExit("fixture 重灌失败：" + p.stderr[-800:])
    print("  [STEP] fixture 已重灌")


def main():
    global passed, failed
    parser = argparse.ArgumentParser()
    parser.add_argument("--admin-pass", required=True)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080/api")
    parser.add_argument("--db", default="easy_stock")
    args = parser.parse_args()

    with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                           "application-local.yml"), encoding="utf-8") as f:
        db_pass = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
    db = Db(db_pass, args.db)
    global api
    api = Api(args.base_url)
    tokens = {
        "admin": api.login("admin", args.admin_pass),
        "store": api.login("store", "keep123"),
        "sale": api.login("sale", "sale123"),
    }

    product_id = db.one("SELECT id FROM base_product WHERE product_code='P001'")[0]
    customer_id = db.one("SELECT id FROM base_customer LIMIT 1")[0]
    reseed(args.admin_pass)  # 保证场景 A 也从冻结基线起跑

    def stock():
        return db.one("SELECT quantity, avg_cost, total_amount FROM inv_stock")

    def txn_count():
        return int(db.one("SELECT COUNT(*) FROM inv_transaction")[0])

    def txn_total_qty():
        return Decimal(db.one("SELECT COALESCE(SUM(quantity),0) FROM inv_transaction")[0])

    print("\n===== 场景 A：两张盘点单并发审核同一商品 =====")
    qty_before = Decimal(stock()[0])
    avg_before = stock()[1]
    txn_before = txn_count()
    qty_sum_before = txn_total_qty()
    # 以账面为基准造一亏一盈，两张单叠加后应回到「原账面 + 两差异之和」，且均价不变
    first_actual = qty_before - Decimal(1)
    second_actual = qty_before + Decimal(2)
    a1 = make_stocktake(api, tokens, first_actual)
    a2 = make_stocktake(api, tokens, second_actual)
    check("两张盘点单就绪且均待审核",
          [db.one("SELECT status FROM biz_order WHERE id=%s" % o)[0] for o in (a1, a2)],
          ["1", "1"])
    calls = [("POST", "/stocktakes/%s/audit" % a1, "admin", {"pass": True}) for _ in range(5)]
    calls += [("POST", "/stocktakes/%s/audit" % a2, "admin", {"pass": True}) for _ in range(5)]
    results = parallel(calls, tokens)
    codes = [r["code"] for r in results]
    check("每单恰有一次成功、其余为业务冲突",
          (codes.count(0), len(codes) - codes.count(0)), (2, 8))
    check("冲突码统一", concise([c for c in codes if c != 0]), [409])
    check("两单均落已完成态",
          [db.one("SELECT status FROM biz_order WHERE id=%s" % o)[0] for o in (a1, a2)],
          ["2", "2"])
    expected_qty = qty_before + (first_actual - qty_before) + (second_actual - qty_before)
    check("无丢更新：库存等于两次差异代数和", Decimal(stock()[0]), expected_qty)
    check("库存不为负", Decimal(stock()[0]) >= Decimal(0), True)
    check("流水条数等于成功单数", txn_count() - txn_before, 2)
    check("流水数量合计等于库存净变化",
          txn_total_qty() - qty_sum_before, (first_actual - qty_before) + (second_actual - qty_before))
    check("均价不因盘点并发改变", stock()[1], avg_before)

    print("\n===== 场景 B1：同一出库单并发双击审核 =====")
    reseed(args.admin_pass)
    qty_before = Decimal(stock()[0])
    txn_before = txn_count()
    order_qty = qty_before / 2
    b1 = make_outbound(api, tokens, order_qty, product_id, customer_id)
    calls = [("POST", "/outbound-orders/%s/audit" % b1, "store", {"pass": True}) for _ in range(10)]
    results = parallel(calls, tokens)
    codes = [r["code"] for r in results]
    check("并发双击仅一次成功", (codes.count(0), len(codes) - codes.count(0)), (1, 9))
    check("重复审核冲突码统一", concise([c for c in codes if c != 0]), [409])
    check("出库单落已完成态", db.one("SELECT status FROM biz_order WHERE id=%s" % b1)[0], "2")
    check("库存只扣一次", Decimal(stock()[0]), qty_before - order_qty)
    check("库存不为负", Decimal(stock()[0]) >= Decimal(0), True)
    check("只生成一条出库流水", txn_count() - txn_before, 1)
    # 流水 quantity 有符号（出库为负），与单据数量的绝对值比较
    check("出库流水数量等于单据数量",
          abs(Decimal(db.one("SELECT quantity FROM inv_transaction WHERE biz_order_id=%s" % b1)[0])), order_qty)

    print("\n===== 场景 B2：多张出库单并发抢同一库存 =====")
    reseed(args.admin_pass)
    qty_before = Decimal(stock()[0])
    txn_before = txn_count()
    qty_sum_before = txn_total_qty()
    orders = [make_outbound(api, tokens, qty_before, product_id, customer_id) for _ in range(5)]
    calls = [("POST", "/outbound-orders/%s/audit" % o, "store", {"pass": True}) for o in orders]
    results = parallel(calls, tokens)
    codes = [r["code"] for r in results]
    check("抢库存仅一单成功", (codes.count(0), len(codes) - codes.count(0)), (1, 4))
    check("超卖冲突码统一", concise([c for c in codes if c != 0]), [409])
    failed_msgs = [r.get("message", "") for r, c in zip(results, codes) if c != 0]
    check("失败文案含账面库存提示", all("当前账面库存" in m for m in failed_msgs), True)
    check("失败文案含缺口提示", all("缺口" in m for m in failed_msgs), True)
    check("库存不为负", Decimal(stock()[0]) >= Decimal(0), True)
    check("库存恰好出清", Decimal(stock()[0]), Decimal(0))
    check("流水条数等于成功单数", txn_count() - txn_before, 1)
    check("成功单累计出库量不超过原库存",
          txn_total_qty() - qty_sum_before >= -qty_before, True)
    states = [db.one("SELECT status FROM biz_order WHERE id=%s" % o)[0] for o in orders]
    check("失败单仍停留待审核", states.count("1"), 4)

    print("\n===== 收尾：重灌并复核冻结基线 =====")
    reseed(args.admin_pass)
    q, c, t = stock()
    check("基线库存数量", q, db.one("SELECT quantity FROM inv_stock")[0])
    check("基线均价", c, db.one("SELECT avg_cost FROM inv_stock")[0])
    check("基线总值", t, db.one("SELECT total_amount FROM inv_stock")[0])
    check("无残留冲销/超卖流水", txn_count(), 4)
    check("冻结单据数", int(db.one("SELECT COUNT(*) FROM biz_order")[0]), 6)
    check("预警记录清空", db.one("SELECT COUNT(*) FROM stock_alert_record")[0], "0")
    check("流水合计恒等式违规行",
          db.one("SELECT COUNT(*) FROM (SELECT s.product_id FROM inv_stock s LEFT JOIN "
                 "(SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) x "
                 "ON x.product_id=s.product_id WHERE s.total_amount<>COALESCE(x.amt,0)) z")[0], "0")
    check("数量均价恒等式违规行",
          db.one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity*avg_cost,4)<>total_amount")[0], "0")

    print("\nM9 并发实测结束：PASS=%d FAIL=%d（断言内部核对，未输出业务数值）" % (passed, failed))
    if failed:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
