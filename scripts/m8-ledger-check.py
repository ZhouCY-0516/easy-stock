#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M8 补跑：冲销后的台账 / 恒等式断言（内部断言，只输出 PASS/FAIL，不复述数值）。

用于 m8-integration.py 在冲销成功后 SQL 别名报错的场景；不写库。
"""
import os
import re
import subprocess

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MYSQL = r"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
with open(os.path.join(ROOT, "easy-stock-server", "src", "main", "resources",
                       "application-local.yml"), encoding="utf-8") as f:
    pwd = re.search(r"\s*password:\s*(\S+)\s*$", f.read(), re.M).group(1).strip("'\"")
env = dict(os.environ)
env["MYSQL_PWD"] = pwd


def run(sql):
    p = subprocess.run([MYSQL, "-uroot", "-h", "127.0.0.1",
                        "--default-character-set=utf8mb4", "easy_stock", "-N", "-B", "-e", sql],
                       capture_output=True, text=True, encoding="utf-8", env=env)
    if p.returncode != 0:
        raise SystemExit("SQL 失败：" + p.stderr.strip())
    return [line.split("\t") for line in p.stdout.strip().splitlines()]


def one(sql):
    return run(sql)[0]


passed = 0


def check(name, actual, expected):
    global passed
    if actual == expected:
        passed += 1
        print("  [PASS] %s" % name)
    else:
        print("  [STOP] %s" % name)
        raise SystemExit("与预期不符，已停手，勿改数据。")


admin_name = one("SELECT real_name FROM sys_user WHERE username='admin'")[0]
store_name = one("SELECT real_name FROM sys_user WHERE username='store'")[0]
sale_name = one("SELECT real_name FROM sys_user WHERE username='sale'")[0]
order_no = one("SELECT order_no FROM biz_order WHERE id=3")[0]

rows = run("SELECT t.id, t.biz_type, t.quantity, t.amount, t.before_quantity, "
           "t.after_quantity, t.unit_cost, u.real_name, o.order_no "
           "FROM inv_transaction t LEFT JOIN sys_user u ON u.id=t.create_by "
           "LEFT JOIN biz_order o ON o.id=t.biz_order_id ORDER BY t.id")
check("台账条数与演示链一致", len(rows), 5)
rev = rows[-1]
check("末条 biz_type 为冲销", rev[1], "REVERSE")
check("冲销数量与原出库相反", rev[2], "185.000")
check("冲销金额与原出库金额相反", rev[3], "3515.0000")
check("冲销前结存等于冲销后回退点", rev[4], "13.000")
check("冲销后结存回到盘点后状态", rev[5], "198.000")
check("冲销单价仍为过账均价", rev[6], "19.0000")
check("冲销操作人为管理员", rev[7], admin_name)
check("冲销仍指向原单", rev[8], order_no)
check("操作人分布符合制审分离", [r[7] for r in rows],
      [admin_name, admin_name, admin_name, store_name, admin_name])
check("制单人不在操作人列", any(r[7] == sale_name for r in rows), False)
check("冲销后库存数量回到盘点后状态", one("SELECT quantity FROM inv_stock")[0], "198.000")
check("冲销后均价逐位不变", one("SELECT avg_cost FROM inv_stock")[0], "19.0000")
check("冲销后总值与盘点后一致", one("SELECT total_amount FROM inv_stock")[0], "3762.0000")
check("被冲销单据状态为已冲销", one("SELECT status FROM biz_order WHERE id=3")[0], "3")
check("流水合计恒等式违规行",
      one("SELECT COUNT(*) FROM (SELECT s.product_id FROM inv_stock s LEFT JOIN "
          "(SELECT product_id, SUM(amount) amt FROM inv_transaction GROUP BY product_id) t "
          "ON t.product_id=s.product_id WHERE s.total_amount<>COALESCE(t.amt,0)) x")[0], "0")
check(" quantity×avg_cost 恒等式违规行",
      one("SELECT COUNT(*) FROM inv_stock WHERE ROUND(quantity*avg_cost,4)<>total_amount")[0], "0")
print("M8 台账补跑全部通过（PASS=%d），未输出任何业务数值。" % passed)
