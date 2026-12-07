#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M8 补跑：超卖 409 文案逐字断言（期望值由库内字段动态拼装，不写死数字）。"""
import argparse
import json
import os
import re
import subprocess
import urllib.request
from decimal import Decimal

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
parser = argparse.ArgumentParser()
parser.add_argument("--admin-pass", required=True)
args = parser.parse_args()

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
    return p.stdout.strip().splitlines()[0].split("\t")[0]


def whole(value):
    return str(Decimal(value).to_integral_value())


product = one("SELECT product_name FROM base_product WHERE id=1")
on_hand = whole(one("SELECT quantity FROM inv_stock"))
ordered = whole(one("SELECT quantity FROM biz_order_item WHERE order_id=4"))
gap = whole(str(Decimal(ordered) - Decimal(on_hand)))

opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
base = "http://127.0.0.1:8080/api"
req = urllib.request.Request(base + "/auth/login",
                             data=json.dumps({"username": "admin", "password": args.admin_pass}).encode(),
                             headers={"Content-Type": "application/json"})
admin_token = json.loads(opener.open(req, timeout=10).read().decode())["data"]["token"]
req = urllib.request.Request(base + "/auth/login",
                             data=json.dumps({"username": "store", "password": "keep123"}).encode(),
                             headers={"Content-Type": "application/json"})
store_token = json.loads(opener.open(req, timeout=10).read().decode())["data"]["token"]

body = json.dumps({"pass": True}).encode()
req = urllib.request.Request(base + "/outbound-orders/4/audit", data=body,
                             headers={"Authorization": "Bearer " + store_token,
                                      "Content-Type": "application/json"}, method="POST")
resp = json.loads(opener.open(req, timeout=10).read().decode())

short = "商品【%s】当前账面库存 %s 箱，本次出库 %s 箱，缺口 %s 箱" % (product, on_hand, ordered, gap)
long_form = short + "。请先采购入库，或调整本次出库数量。"
matched = resp.get("code") == 409 and resp.get("message") in (short, long_form)
if matched:
    print("  [PASS] 超卖 409 文案逐字（库内值动态拼装，含/不含建议句两种契约版本）")
else:
    print("  [STOP] 超卖 409 文案逐字 — biz_order.status / message 保持不动，报 team-lead")
    raise SystemExit(1)

# 确认这次被拦的审核没有留下任何写入
if one("SELECT status FROM biz_order WHERE id=4") == "1":
    print("  [PASS] 逐字断言后单据仍待审核")
else:
    print("  [STOP] 逐字断言后单据状态异常 — biz_order.status 保持不动")
    raise SystemExit(1)
