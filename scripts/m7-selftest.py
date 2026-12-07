#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M7 自测：P09 毛利率字段 + 报表四接口 + status=3 排除 + 角色隔离。

前置：8080 后端已启动，fixture 为当前基线（出库单 id=3 已完成，13/19.0000/247.0000）。
注意：本脚本会真冲销出库单 id=3（status 2→3），跑完必须重灌 fixture 恢复基线。
口令不写进脚本：admin 口令由 --admin-pass 传入，DB 口令从 application-local.yml 读。
"""
import argparse
import datetime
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

    def login(self, username, password):
        return self.ok("POST", "/auth/login", body={"username": username, "password": password})["token"]


class Db:
    def __init__(self, password):
        self.env = dict(os.environ)
        self.env["MYSQL_PWD"] = password

    def one(self, sql, tries=3):
        for i in range(tries):
            p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                                "--default-character-set=utf8mb4", "easy_stock", "-N", "-B", "-e", sql],
                               capture_output=True, text=True, encoding="utf-8", env=self.env)
            if p.returncode != 0:
                raise SystemExit(p.stderr)
            out = p.stdout.strip()
            if out:
                return out.splitlines()[0].split("\t")
            print("[warn] 空返回，重试 %d：%s" % (i + 1, sql[:60]))
        raise SystemExit("连续空返回：" + sql)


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

    print("\n=== A. P09 毛利率字段（后端算好 + 角色隔离）===")
    d_admin = api.ok("GET", "/outbound-orders/3", admin)
    check("ADMIN grossProfit", str(d_admin["grossProfit"]), "1295.0")
    check("ADMIN grossProfitRate = 0.2692", str(d_admin["grossProfitRate"]), "0.2692")
    d_store = api.ok("GET", "/outbound-orders/3", store)
    check("WAREHOUSE grossProfit=null", d_store["grossProfit"], None)
    check("WAREHOUSE grossProfitRate=null", d_store["grossProfitRate"], None)
    d_sale = api.ok("GET", "/outbound-orders/3", sale)
    check("SALES grossProfitRate=null", d_sale["grossProfitRate"], None)
    list_admin = api.ok("GET", "/outbound-orders?pageSize=20", admin)
    row3 = [r for r in list_admin["records"] if r["id"] == "3"]
    check("列表也下发毛利率", str(row3[0]["grossProfitRate"]), "0.2692")

    print("\n=== B. #57 销售汇总（后端聚合 + 角色裁剪）===")
    s_admin = api.ok("GET", "/reports/sales/summary?pageSize=10", admin)
    check("summary.salesAmount", str(s_admin["summary"]["salesAmount"]), "4810.0")
    check("summary.orderCount", s_admin["summary"]["orderCount"], 1)
    check("summary.totalQuantity", str(s_admin["summary"]["totalQuantity"]), "185.0")
    check("summary.grossProfit", str(s_admin["summary"]["grossProfit"]), "1295.0")
    check("排名条数", s_admin["total"], 1)
    r0 = s_admin["records"][0]
    check("排名 rank", r0["rank"], 1)
    check("排名 groupKey", r0["groupKey"], "A4 复印纸 70g")
    check("排名 amount", str(r0["amount"]), "4810.0")
    check("排名 avgPrice", str(r0["avgPrice"]), "26.0")
    s_store = api.ok("GET", "/reports/sales/summary", store)
    check("WAREHOUSE summary.salesAmount=null", s_store["summary"]["salesAmount"], None)
    check("WAREHOUSE summary.grossProfit=null", s_store["summary"]["grossProfit"], None)
    check("WAREHOUSE 行 amount=null", s_store["records"][0]["amount"], None)
    check("WAREHOUSE 行 avgPrice=null", s_store["records"][0]["avgPrice"], None)
    s_sale = api.ok("GET", "/reports/sales/summary", sale)
    check("SALES 仅本人单据销售额", str(s_sale["summary"]["salesAmount"]), "4810.0")
    check("SALES summary.grossProfit=null", s_sale["summary"]["grossProfit"], None)
    for gb in ("CATEGORY", "CUSTOMER", "MONTH"):
        resp = api.ok("GET", "/reports/sales/summary?groupBy=%s" % gb, admin)
        check("groupBy=%s 排名条数" % gb, resp["total"], 1)
    bad_gb = api.call("GET", "/reports/sales/summary?groupBy=NOPE", admin)
    check("非法 groupBy → 400", bad_gb["code"], 400)

    print("\n=== C. #58 销售趋势（缺日补 0）===")
    # 不用 date.today()：fixture 是「运行时当天」建单，跨天复跑时会错位。
    # 以库里那张已完成出库单的 order_date 为准，脚本任何一天跑都成立。
    order_day = datetime.date.fromisoformat(db.one("SELECT order_date FROM biz_order WHERE id=3")[0])
    y = (order_day - datetime.timedelta(days=1)).isoformat()
    t = order_day.isoformat()
    tm = (order_day + datetime.timedelta(days=1)).isoformat()
    tr = api.ok("GET", "/reports/sales/trend?startDate=%s&endDate=%s&type=AMOUNT" % (y, tm), admin)
    check("趋势点数（含补 0）", len(tr), 3)
    check("前一日补 0", str(tr[0]["value"]), "0.0")
    check("今日金额", str(tr[1]["value"]), "4810.0")
    check("后一日补 0", str(tr[2]["value"]), "0.0")
    trq = api.ok("GET", "/reports/sales/trend?startDate=%s&endDate=%s&type=QUANTITY" % (t, t), admin)
    check("QUANTITY 口径今日数量", str(trq[0]["value"]), "185.0")
    bad_type = api.call("GET", "/reports/sales/trend?type=NOPE", admin)
    check("非法 type → 400", bad_type["code"], 400)

    print("\n=== D. #59/#60 利润报表（仅 ADMIN）===")
    p = api.ok("GET", "/reports/profit/summary", admin)
    check("totalSalesAmount", str(p["totalSalesAmount"]), "4810.0")
    check("totalCostAmount", str(p["totalCostAmount"]), "3515.0")
    check("grossProfit", str(p["grossProfit"]), "1295.0")
    check("grossProfitRate", str(p["grossProfitRate"]), "0.2692")
    check("orderCount", p["orderCount"], 1)
    check("productCount", p["productCount"], 1)
    for who, token in (("WAREHOUSE", store), ("SALES", sale)):
        check("%s profit/summary → 403" % who,
              api.call("GET", "/reports/profit/summary", token)["code"], 403)
        check("%s profit/list → 403" % who,
              api.call("GET", "/reports/profit/list", token)["code"], 403)
    pl = api.ok("GET", "/reports/profit/list?pageSize=10", admin)
    check("利润榜 rank", pl["records"][0]["rank"], 1)
    check("利润榜 groupKey", pl["records"][0]["groupKey"], "A4 复印纸 70g")
    check("利润榜 costAmount", str(pl["records"][0]["costAmount"]), "3515.0")
    check("利润榜 rate", str(pl["records"][0]["grossProfitRate"]), "0.2692")
    check("不传 trendGroupBy 时 trend 为 null", pl.get("trend"), None)
    plday = api.ok("GET", "/reports/profit/list?trendGroupBy=DAY&startDate=%s&endDate=%s" % (y, tm), admin)
    check("毛利趋势 DAY 点数", len(plday["trend"]), 3)
    check("毛利趋势今日毛利", str(plday["trend"][1]["grossProfit"]), "1295.0")
    check("毛利趋势今日率", str(plday["trend"][1]["grossProfitRate"]), "0.2692")
    plmonth = api.ok("GET", "/reports/profit/list?trendGroupBy=MONTH&startDate=%s&endDate=%s" % (y, tm), admin)
    month_key = t[:7]
    month_point = [p for p in plmonth["trend"] if p["date"] == month_key]
    check("毛利趋势 MONTH 含单据月份", len(month_point), 1)
    check("毛利趋势 MONTH 毛利", str(month_point[0]["grossProfit"]), "1295.0")
    check("毛利趋势 MONTH 率", str(month_point[0]["grossProfitRate"]), "0.2692")
    check("非法 trendGroupBy → 400",
          api.call("GET", "/reports/profit/list?trendGroupBy=NOPE", admin)["code"], 400)
    bad_profit_gb = api.call("GET", "/reports/profit/list?groupBy=CUSTOMER", admin)
    check("利润榜 CUSTOMER 维度 → 400", bad_profit_gb["code"], 400)

    print("\n=== E. 权限码存在性（SQL）===")
    code = ("SELECT COUNT(*) FROM sys_role_permission rp JOIN sys_permission p ON p.id=rp.permission_id "
            "WHERE rp.role_id=%s AND p.perm_code='%s'")
    check("ADMIN report:sales", db.one(code % (1, "report:sales"))[0], "1")
    check("ADMIN report:profit", db.one(code % (1, "report:profit"))[0], "1")
    check("WAREHOUSE report:sales", db.one(code % (2, "report:sales"))[0], "1")
    check("WAREHOUSE report:profit（应无）", db.one(code % (2, "report:profit"))[0], "0")
    check("SALES report:sales", db.one(code % (3, "report:sales"))[0], "1")
    check("SALES report:profit（应无）", db.one(code % (3, "report:profit"))[0], "0")

    print("\n=== F. status=3 排除（真冲销出库单 id=3）===")
    api.ok("POST", "/outbound-orders/3/reverse", admin, {"reason": "M7 selftest 冲销后报表归零"})
    check("原单 status=3", db.one("SELECT status FROM biz_order WHERE id=3")[0], "3")
    p_after = api.ok("GET", "/reports/profit/summary", admin)
    check("冲销后 totalSalesAmount", str(p_after["totalSalesAmount"]), "0.0")
    check("冲销后 totalCostAmount", str(p_after["totalCostAmount"]), "0.0")
    check("冲销后 grossProfit", str(p_after["grossProfit"]), "0.0")
    check("冲销后 grossProfitRate（除零 0）", str(p_after["grossProfitRate"]), "0.0")
    check("冲销后 orderCount", p_after["orderCount"], 0)
    s_after = api.ok("GET", "/reports/sales/summary", admin)
    check("冲销后 summary.salesAmount", str(s_after["summary"]["salesAmount"]), "0.0")
    check("冲销后排名条数", s_after["total"], 0)
    tr_after = api.ok("GET", "/reports/sales/trend?startDate=%s&endDate=%s" % (t, t), admin)
    check("冲销后趋势今日补 0", str(tr_after[0]["value"]), "0.0")
    pl_after = api.ok("GET", "/reports/profit/list", admin)
    check("冲销后利润榜条数", pl_after["total"], 0)

    print("\n" + "=" * 72)
    print("M7 自测结果：PASS=%d  FAIL=%d" % (PASS, FAIL))
    print("注意：本脚本真冲销了出库单 id=3，收尾必须重灌 fixture 恢复基线。")
    print("=" * 72)
    if FAIL:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
