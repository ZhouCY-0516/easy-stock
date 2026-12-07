#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M8 收尾：重灌后的冻结基线内部断言（只输出 PASS/FAIL，不复述数值）。"""
import argparse
import json
import os
import re
import subprocess
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                       "application-local.yml"), encoding="utf-8") as f:
    pwd = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
env = dict(os.environ)
env["MYSQL_PWD"] = pwd


def one(sql):
    p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                        "--default-character-set=utf8mb4", "easy_stock", "-N", "-B", "-e", sql],
                       capture_output=True, text=True, encoding="utf-8", env=env)
    if p.returncode != 0:
        raise SystemExit(p.stderr)
    return p.stdout.strip().splitlines()[0].split("\t")


passed = 0


def check(name, actual, expected):
    global passed
    if actual == expected:
        passed += 1
        print("  [PASS] %s" % name)
    else:
        print("  [STOP] %s" % name)
        raise SystemExit("基线不符，已停手。")


check("基线库存数量", one("SELECT quantity FROM inv_stock")[0], "13.000")
check("基线均价", one("SELECT avg_cost FROM inv_stock")[0], "19.0000")
check("基线总值", one("SELECT total_amount FROM inv_stock")[0], "247.0000")
check("基线流水条数", one("SELECT COUNT(*) FROM inv_transaction")[0], "4")
check("无 REVERSE 残留", one("SELECT COUNT(*) FROM inv_transaction WHERE biz_type='REVERSE'")[0], "0")
check("基础单据数", one("SELECT COUNT(*) FROM biz_order")[0], "6")
check("出库单回到已完成态", one("SELECT status FROM biz_order WHERE id=3")[0], "2")
check("预警记录清空", one("SELECT COUNT(*) FROM stock_alert_record")[0], "0")
check("两条恒等式均无违规", one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity*avg_cost,4)<>total_amount")[0], "0")

parser = argparse.ArgumentParser()
parser.add_argument("--admin-pass", required=True)
args = parser.parse_args()

opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
base = "http://127.0.0.1:8080/api"
req = urllib.request.Request(base + "/auth/login",
                             data=json.dumps({"username": "admin", "password": args.admin_pass}).encode(),
                             headers={"Content-Type": "application/json"})
token = json.loads(opener.open(req, timeout=10).read().decode())["data"]["token"]
req2 = urllib.request.Request(base + "/reports/profit/summary",
                              headers={"Authorization": "Bearer " + token})
data = json.loads(opener.open(req2, timeout=10).read().decode())["data"]
check("利润销售额", str(data["totalSalesAmount"]), "4810.0")
check("利润成本额", str(data["totalCostAmount"]), "3515.0")
check("利润毛利", str(data["grossProfit"]), "1295.0")
check("利润率", str(data["grossProfitRate"]), "0.2692")
print("M8 收尾基线断言全部通过（PASS=%d），未输出任何业务数值。" % passed)
