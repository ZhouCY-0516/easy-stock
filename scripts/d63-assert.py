#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""D63 内部断言：Q14 单据打印补实现 + preview 一键填充口径裁定。

纪律（护栏 §八 / 用户偏好）：
- 所有数字核对一律程序化读文件做字符串比较，不在输出里复述测量数值。
- 断言只输出 PASS / FAIL，不复述数值。
- 白名单 + 说明位置，不追求「自查计数归零」。
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
results = []


def check(name, cond, note=''):
    results.append((name, bool(cond), note))


def read(rel):
    return (ROOT / rel).read_text(encoding='utf-8')


def lines(rel):
    return len(read(rel).splitlines())


# ---------- 一、变更控制：必须先有 D63 才能动 src/** ----------
dec = read('docs/decisions-g1.md')
check('A1 决策卡存在 D63 标题', '## D63 ·' in dec)
check('A2 D63 说明覆盖 site-spec P2 口径', 'site-spec.md' in dec and '明确不做' in dec)
check('A3 D63 声明未放开导出', '不做的' in dec and 'Excel 导出' in dec)
check('A4 D63 声明不动 D28', '不动 D28' in dec)
check('A5 D63 声明必须重新构建', 'npm run build' in dec)
check('A6 决策卡编号上限为 D63', max(int(x) for x in re.findall(r'\bD(\d+)\b', dec)) == 63)

site = read('docs/site-spec.md')
check('A7 site-spec 层 3 已移出单据打印',
      re.search(r'层 3 · 上线后迭代（P2）[^\n]*\n', site) is not None
      and '单据打印' not in re.search(r'层 3 · 上线后迭代（P2）[^\n]*', site).group(0))
check('A8 site-spec 有 D63 变更注记', 'D63 变更' in site and 'D63' in site)
check('A9 site-spec 注记仍禁止 Excel 导出', 'FR-66' in site and 'R-8' in site)

# ---------- 二、实现：只碰约定的 3 个前端文件 ----------
# 断言要在「提交前」「提交后」「HEAD 之后又有小提交」三种状态下都能复跑：
# 来源 = 工作区 diff ∪ 「D63 特性提交」的文件清单。特性提交按 commit message
# 定位而不硬编码 hash，这样后续任何小提交都不会让清单变空、误判 B1。
import subprocess


def git_names(args):
    r = subprocess.run(['git'] + args, cwd=str(ROOT), capture_output=True)
    return {ln.strip() for ln in r.stdout.decode('utf-8', errors='replace').splitlines() if ln.strip()}


changed = git_names(['diff', '--name-only'])
r = subprocess.run(['git', 'log', '--all', '--format=%H', '--grep=Q14 单据打印补实现', '-1'],
                   cwd=str(ROOT), capture_output=True)
d63 = r.stdout.decode('utf-8', errors='replace').strip().splitlines()
if d63:
    changed |= git_names(['show', '--pretty=format:', '--name-only', d63[0]])
else:
    changed |= git_names(['show', '--pretty=format:', '--name-only', 'HEAD'])
src_changed = {c for c in changed if c.startswith('easy-stock-web/src/')}
allowed_src = {
    'easy-stock-web/src/styles/index.scss',
    'easy-stock-web/src/views/purchase/inbound/index.vue',
    'easy-stock-web/src/views/sale/outbound/index.vue',
}
check('B1 src 改动集合恰好 3 个文件', src_changed == allowed_src,
      '' if src_changed == allowed_src else str(sorted(src_changed)))
check('B2 后端零改动', not any(c.startswith('easy-stock-server/') for c in changed))
check('B3 无新增/删除 src 文件', all((ROOT / c).is_file() for c in src_changed))

scss = read('easy-stock-web/src/styles/index.scss')
check('B4 全局有 @media print', '@media print' in scss)
check('B5 打印隔离用 body.es-printing 白名单', 'body.es-printing .es-print-sheet' in scss)
check('B6 打印时隐藏 es-no-print', '.es-no-print' in scss)
check('B7 打印抬头 es-print-only', '.es-print-only' in scss)
check('B8 打印样式不依赖 drawer 内部层级做隔离', 'visibility: hidden' in scss and 'visibility: visible' in scss)

for tag, rel, title in [
    ('IN', 'easy-stock-web/src/views/purchase/inbound/index.vue', '采购入库单'),
    ('OUT', 'easy-stock-web/src/views/sale/outbound/index.vue', '销售出库单'),
]:
    t = read(rel)
    check(f'B9-{tag} 详情区挂 es-print-sheet', 'es-print-sheet' in t)
    check(f'B10-{tag} 有打印按钮', '打印单据' in t and '@click="printDetail"' in t)
    check(f'B11-{tag} printDetail 调 window.print', 'window.print()' in t and 'function printDetail' in t)
    check(f'B12-{tag} 挂 es-printing class', "classList.add('es-printing')" in t)
    check(f'B13-{tag} afterprint 还原', "removeEventListener('afterprint', restore)" in t)
    check(f'B14-{tag} 卸载兜底还原', "classList.remove('es-printing')" in t)
    check(f'B15-{tag} 打印抬头含单据类型', title in t and 'es-print-head' in t)
    check(f'B16-{tag} 按钮带 es-no-print', 'es-no-print es-detail-actions' in t)
    check(f'B17-{tag} 打印入口不引入新权限码', 'hasPermission' not in t.split('printDetail')[0][-400:])

# ---------- 三、决策 A：一键填充保持现状，只清口径 ----------
check('C1 env.production 仍为 false',
      'VITE_DEMO_ACCOUNT_ENABLED=false' in read('easy-stock-web/.env.production'))
check('C2 env.development 仍为 true',
      'VITE_DEMO_ACCOUNT_ENABLED=true' in read('easy-stock-web/.env.development'))
check('C3 登录页业务代码零改动',
      'easy-stock-web/src/views/login/index.vue' not in changed)
check('C4 start-demo.sh 零改动（dev 侧提示本就正确）',
      'start-demo.sh' not in changed)
bat = read('启动演示.bat')
check('C5 .bat 第 33 行改为手工输入提示', 'enter your account manually' in bat)
check('C6 .bat 不再含 demo-account / fill button',
      'demo-account' not in bat and 'fill button' not in bat)
check('C7 .bat 保持纯 ASCII', all(ord(c) < 128 for c in bat))
check('C8 .bat 未改启动命令', 'npm run preview' not in bat and 'start "EasyStock-Backend"' in bat)

t3 = read('docs/collaboration/T-ITER-03-launcher-polling.md')
check('C9 T-ITER-03 标为最终版 v2', '这是最终版' in t3 and 'D63' in t3)
# 白名单：v2 变更摘要里「引用第一版旧文本」是合规例外，必须带引用标记，
# 且全文要有最终裁定句。追求「命中数归零」会把这类说明位置判成违规。
legacy_hits = [ln for ln in t3.splitlines() if '尚未裁定' in ln]
check('C10 T-ITER-03 无「未标注为引用的待裁定」口径',
      all(('v2' in ln or '第一版' in ln or '过期口径' in ln) for ln in legacy_hits)
      and '现已按 D63 裁定' in t3,
      '' if legacy_hits else '')
check('C11 T-ITER-03 C6 改为不产生增删', '不产生增删' in t3)
check('C12 T-ITER-03 明确不要 revert', 'revert' in t3)

manual = read('docs/user-manual.md')
check('C13 手册 Q14 写明打印入口位置', '打印单据' in manual and '查看详情' in manual)
check('C14 手册 Q15 澄清 preview 手工输入', 'npm run preview' in manual and '手工输入' in manual)
check('C15 手册登录页说明带 preview 边界', '启动演示.bat' in manual)

walk = read('docs/manual-walkthrough-record.md')
check('C16 复走记录保留原始「对不上」结论', '| Q14 | 单据打印 | **对不上** |' in walk)
check('C17 复走记录追加后续裁定段落', '## 八、后续裁定与复测' in walk and 'D63' in walk)
check('C18 复走记录如实标注未跑打印预览', '未代跑真实打印预览' in walk)

resp = read('docs/review-response.md')
check('C19 复评说明已裁定段', '已裁定并处理' in resp and 'D63' in resp)
check('C20 复评说明不再写「待裁定」', '待负责人裁定' not in resp)
check('C21 复评说明保留导出未做', 'FR-66' in resp and '报表导出按钮未做' in resp)

plan = read('docs/content-plan.md')
check('C22 演示脚本补 preview 边界注记', '演示启动方式边界（D63' in plan)
check('C23 演示脚本不打开开关', '不要为了省这几秒去改环境变量或改代码' in plan)
check('C24 13 步脚本正文仍含一键填充（冻结内容不改）', '用一键填充切' in plan)

# ---------- 四、口径 / 编号 / 索引 ----------
check('D1 README 决策卡编号到 D63', 'D1–D63' in read('README.md'))
check('D2 README 进度清单勾选 Q14', '- [x] **Q14' in read('README.md'))
check('D3 README 不再有待负责人裁定', '待负责人裁定' not in read('README.md'))
check('D4 里程碑台账编号到 D63', 'D1–D63' in read('docs/milestone-log.md'))
check('D5 里程碑台账区分队友 PR 与 D63', '不属于队友 PR 的改动范围' in read('docs/milestone-log.md'))
check('D6 护栏文件编号到 D63', 'D1–D63' in read('.workbuddy/skills/easystock-rules/SKILL.md'))
tei = read('docs/test-evidence-index.md')
check('D8 测试索引登记 d63-assert.py', 'scripts/d63-assert.py' in tei)
check('D9 测试索引标注未代跑打印预览', '未代跑' in tei and '打印对话框真实预览' in tei)
check('D10 测试索引不再写「未逐页复走」', '此项未逐页复走' not in tei)
check('D11 测试索引仍标注导出本期不做', 'FR-66' in tei and '本期不做' in tei)
check('D12 d63-assert.py 自身存在', (ROOT / 'scripts' / 'd63-assert.py').is_file())

# 索引行数：所有「单文件」行按磁盘实际行数；聚合统计与 PPT 行为白名单例外
SKIP = {'easy-stock-web/mock/', 'easy-stock-server/', 'easy-stock-web/',
        '存易通课程答辩/存易通课程答辩.pptx'}
path_re = re.compile(r'^\|\s*\x60([^\x60]+)\x60')
bad = []
for ln in read('README.md').splitlines():
    m = path_re.match(ln)
    if not m or m.group(1) in SKIP:
        continue
    f = ROOT / m.group(1)
    if not f.is_file():
        continue
    parts = ln.rsplit('|', 2)
    if len(parts) < 3 or not parts[1].strip().isdigit():
        continue
    if int(parts[1].strip()) != len(f.read_text(encoding='utf-8').splitlines()):
        bad.append(m.group(1))
check('D7 README 索引行数全量对齐磁盘', not bad, '' if not bad else str(bad))

# ---------- 五、构建产物 ----------
dist = ROOT / 'easy-stock-web' / 'dist'
check('E1 dist/index.html 存在', (dist / 'index.html').is_file())
assets = list((dist / 'assets').glob('*')) if (dist / 'assets').is_dir() else []
css_has_print = any('@media print' in f.read_text(encoding='utf-8', errors='replace') for f in assets if f.suffix == '.css')
js_has_flag = any('es-printing' in f.read_text(encoding='utf-8', errors='replace') for f in assets if f.suffix == '.js')
js_has_btn = any('打印单据' in f.read_text(encoding='utf-8', errors='replace') for f in assets if f.suffix == '.js')
check('E2 产物含 @media print', css_has_print)
check('E3 产物含 es-printing 隔离', js_has_flag)
check('E4 产物含打印按钮文案', js_has_btn)
mock_leak = any('A4复印纸' in f.read_text(encoding='utf-8', errors='replace') for f in assets)
check('E5 生产产物 0 处 mock 示例值（D43）', not mock_leak)
check('E6 旧产物备份已清理', not (ROOT / 'easy-stock-web' / 'dist_before_d63_backup').exists())
check('E7 工作区无未追踪垃圾',
      'dist_before_d63_backup' not in subprocess.run(
          ['git', 'status', '--short'], cwd=str(ROOT), capture_output=True
      ).stdout.decode('utf-8', errors='replace'))

# ---------- 汇总 ----------
failed = [r for r in results if not r[1]]
for name, ok, note in results:
    print(('PASS ' if ok else 'FAIL ') + name + (('  # ' + note) if (note and not ok) else ''))
print('-' * 46)
print('TOTAL', len(results), 'PASS', len(results) - len(failed), 'FAIL', len(failed))
sys.exit(1 if failed else 0)
