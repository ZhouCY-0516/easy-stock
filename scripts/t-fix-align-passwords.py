#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""T-FIX：重灌 fixture 并对齐前端一键填充的三账号口令。

- 口令从前端 demoAccounts 数组读取，不写死、不在输出中复述。
- 不改业务代码：重灌走 seed-demo-data.py；store/sale 口令用管理员的用户修改接口。
- 所有核对只输出 PASS/FAIL + 断言名。
"""
import json
import os
import re
import subprocess
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FRONT_LOGIN = os.path.join(ROOT, "easy-stock-web", "src", "views", "login", "index.vue")
SEED = os.path.join(ROOT, "scripts", "seed-demo-data.py")
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
BASE = "http://127.0.0.1:8080/api"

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
        raise SystemExit("断言失败，停手报 team-lead。")


def read_demo_password():
    """从 demoAccounts 的三条记录里取 password，要求三者一致。"""
    text = open(FRONT_LOGIN, encoding="utf-8").read()
    block = text.split("const demoAccounts = [", 1)[1].split("]", 1)[0]
    pairs = re.findall(r"username:\s*'([^']+)'\s*,\s*password:\s*'([^']+)'", block)
    usernames = {u for u, _ in pairs}
    passwords = {p for _, p in pairs}
    if not {"admin", "store", "sale"}.issubset(usernames) or len(passwords) != 1:
        raise SystemExit("demoAccounts 解析失败或三账号口令不一致")
    return pairs, passwords.pop()


class Api:
    def __init__(self, base):
        self.base = base.rstrip("/")

    def call(self, method, path, token=None, body=None, expect_ok=True):
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json;charset=UTF-8"}
        if token:
            headers["Authorization"] = "Bearer " + token
        req = urllib.request.Request(self.base + path, data=data, headers=headers, method=method)
        with opener.open(req, timeout=60) as resp:
            result = json.loads(resp.read().decode("utf-8"))
        if expect_ok and result.get("code") != 0:
            raise SystemExit("接口失败：%s %s -> [%s]" % (method, path, result.get("code")))
        return result

    def ok(self, method, path, token=None, body=None):
        return self.call(method, path, token, body)["data"]

    def login_code(self, username, password):
        return self.call("POST", "/auth/login",
                         body={"username": username, "password": password},
                         expect_ok=False)["code"]


def main():
    pairs, demo_password = read_demo_password()
    api = Api(BASE)

    print("\n===== 默认模式重灌 fixture =====")
    p = subprocess.run([sys.executable, SEED, "--admin-password", demo_password],
                       cwd=ROOT, capture_output=True, text=True, encoding="utf-8")
    if p.returncode != 0:
        raise SystemExit("fixture 重灌失败：" + p.stderr[-800:])
    print("  [STEP] fixture 已重灌")

    admin_token = api.ok("POST", "/auth/login", body={"username": "admin", "password": demo_password})["token"]
    users = api.ok("GET", "/users?pageSize=100", admin_token)["records"]
    by_name = {u["username"]: u for u in users}
    check("三账号均存在", all(name in by_name for name in ("admin", "store", "sale")), True)

    print("\n===== 对齐 store / sale 口令（管理员用户修改接口）=====")
    for username in ("store", "sale"):
        user = by_name[username]
        body = {
            "username": user["username"],
            "realName": user["realName"],
            "roleId": str(user["roleId"]),
            "status": user["status"],
            "password": demo_password,
        }
        api.ok("PUT", "/users/%s" % user["id"], admin_token, body)
        print("  [STEP] %s 口令已对齐" % username)

    print("\n===== 三项登录断言 =====")
    for username, password in pairs:
        check("login_%s" % username, api.login_code(username, password), 0)

    print("\n===== 冻结基线内部断言 =====")
    with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                           "application-local.yml"), encoding="utf-8") as f:
        db_password = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
    env = dict(os.environ)
    env["MYSQL_PWD"] = db_password

    def one(sql):
        r = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                            "--default-character-set=utf8mb4", "easy_stock", "-N", "-B", "-e", sql],
                           capture_output=True, text=True, encoding="utf-8", env=env)
        if r.returncode != 0:
            raise SystemExit(r.stderr.strip())
        return r.stdout.strip().splitlines()[0].split("\t")

    check("基线库存数量", one("SELECT quantity FROM inv_stock")[0], "13.000")
    check("基线均价", one("SELECT avg_cost FROM inv_stock")[0], "19.0000")
    check("基线总值", one("SELECT total_amount FROM inv_stock")[0], "247.0000")
    check("基线流水条数", one("SELECT COUNT(*) FROM inv_transaction")[0], "4")
    check("含盘点盘亏流水",
          one("SELECT COUNT(*) FROM inv_transaction WHERE biz_type='STOCKTAKE_LOSS'")[0], "1")
    check("冻结单据数", one("SELECT COUNT(*) FROM biz_order")[0], "6")
    check("预警记录清空", one("SELECT COUNT(*) FROM stock_alert_record")[0], "0")
    check("流水合计恒等式违规行",
          one("SELECT COUNT(*) FROM (SELECT s.product_id FROM inv_stock s LEFT JOIN "
              "(SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) x "
              "ON x.product_id=s.product_id WHERE s.total_amount<>COALESCE(x.amt,0)) z")[0], "0")
    check("数量均价恒等式违规行",
          one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity*avg_cost,4)<>total_amount")[0], "0")

    summary = api.ok("GET", "/reports/profit/summary", admin_token)
    check("报表销售额", str(summary["totalSalesAmount"]), "4810.0")
    check("报表成本额", str(summary["totalCostAmount"]), "3515.0")
    check("报表毛利", str(summary["grossProfit"]), "1295.0")
    check("报表毛利率", str(summary["grossProfitRate"]), "0.2692")

    print("\nT-FIX 结束：PASS=%d FAIL=%d（未复述口令或业务数值）" % (passed, failed))
    if failed:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
