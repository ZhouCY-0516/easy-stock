-- =====================================================================
-- 存易通 EasyStock · 引导数据（build-time bootstrap）
-- 依据：docs/site-spec.md §2.2 权限矩阵 / §3.2 菜单分组 / §5.2 权限码清单
--       决策 D40（系统级引导数据走 SQL，业务数据仍按 D9 页面录入）
-- 执行：mysql -u root -p easy_stock < docs/sql/data.sql
--      （库名由命令行指定，本文件【不含】USE 语句——换库名仍可复用，也避免在
--       未建库时误连到默认库；D60）
-- 可重复执行：先清空引导表再插入（不含任何业务数据）
--
-- ⚠ 本文件不插入任何账号：
--    密码必须是 BCrypt 哈希，SQL 里算不出来。首个 admin 由后端启动初始化器
--    AdminBootstrap 在「sys_user 中不存在 ADMIN 角色账号」时创建，
--    默认密码取 easy-stock.bootstrap.admin-password（默认 123456）。
--    见 docs/database-design.md §八。
-- =====================================================================

SET NAMES utf8mb4;
SET SQL_SAFE_UPDATES = 0;  -- 允许无 WHERE 的 DELETE（Workbench 安全更新模式会拦，见报错 1175）

-- 清空（顺序：先关联表，再权限，再角色）
DELETE FROM sys_role_permission;
DELETE FROM sys_permission;
DELETE FROM sys_role;

-- ---------------------------------------------------------------------
-- 1. 三个角色（role_code 是代码判断依据，不可改）
-- ---------------------------------------------------------------------
INSERT INTO sys_role (id, role_code, role_name, description, status) VALUES
  (1, 'ADMIN',     '系统管理员', '管账号与角色权限、审核全部单据、查看全部报表', 1),
  (2, 'WAREHOUSE', '仓管员',     '收货入库、发起盘点、处理预警、查库存流水',     1),
  (3, 'SALES',     '销售员',     '开销售出库单、维护客户档案、看销量报表',       1);

-- ---------------------------------------------------------------------
-- 2. 目录（perm_type=1）：6 个一级分组
-- ---------------------------------------------------------------------
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, icon, sort) VALUES
  (1, 0, '基础档案', 'dir:base',  1, NULL, 'Files',          10),
  (2, 0, '采购管理', 'dir:pur',   1, NULL, 'ShoppingCartFull', 20),
  (3, 0, '销售管理', 'dir:sale',  1, NULL, 'SoldOut',        30),
  (4, 0, '库存管理', 'dir:inv',   1, NULL, 'Box',            40),
  (5, 0, '报表中心', 'dir:rpt',   1, NULL, 'DataAnalysis',   50),
  (6, 0, '系统管理', 'dir:sys',   1, NULL, 'Setting',        60);

-- ---------------------------------------------------------------------
-- 3. 菜单（perm_type=2）：16 个页面入口中「有导航入口」的全部叶子
--    注意：不含「操作日志」——D5 / R-9 要求导航不得出现该入口。
--    **D44 补充**：连 `log:view` 按钮权限码也不再插入——`/api/logs` 接口已删除，
--    保留权限码会在角色权限页留下一个「勾了也没用」的幽灵权限。审计留痕查 `sys_operation_log` 表即可。
-- ---------------------------------------------------------------------
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, icon, sort) VALUES
  (10,  0, '工作台',     'dashboard:view',  2, '/dashboard',             'Odometer',      1),
  (21,  1, '商品管理',   'product:list',    2, '/base/product',          'Goods',        11),
  (22,  1, '商品分类',   'category:list',   2, '/base/category',         'Grid',         12),
  (23,  1, '供应商管理', 'supplier:list',   2, '/base/supplier',         'Van',          13),
  (24,  1, '客户管理',   'customer:list',   2, '/base/customer',         'User',         14),
  (31,  2, '采购入库',   'inbound:list',    2, '/purchase/inbound',      'ShoppingCart', 21),
  (41,  3, '销售出库',   'outbound:list',   2, '/sale/outbound',         'Sell',         31),
  (51,  4, '实时库存',   'inventory:view',  2, '/inventory/stock',       'Box',          41),
  (52,  4, '库存预警',   'alert:view',      2, '/inventory/alert',       'WarningFilled',42),
  (53,  4, '库存盘点',   'stocktake:list',  2, '/inventory/stocktaking', 'Finished',     43),
  (54,  4, '库存流水',   'transaction:view',2, '/inventory/transaction', 'Tickets',      44),
  (61,  5, '销量报表',   'report:sales',    2, '/report/sales',          'Histogram',    51),
  (62,  5, '利润报表',   'report:profit',   2, '/report/profit',         'TrendCharts',  52),
  (71,  6, '用户管理',   'user:list',       2, '/system/user',           'UserFilled',   61);

-- ---------------------------------------------------------------------
-- 4. 按钮（perm_type=3）：后端 @RequirePermission 与前端 v-permission 共用
-- ---------------------------------------------------------------------
INSERT INTO sys_permission (id, parent_id, perm_name, perm_code, perm_type, path, icon, sort) VALUES
  (100, 21,  '新增商品',     'product:create',   3, NULL, NULL, 1),
  (101, 21,  '编辑商品',     'product:update',   3, NULL, NULL, 2),
  (102, 21,  '删除商品',     'product:delete',   3, NULL, NULL, 3),
  (110, 22,  '编辑分类',     'category:edit',    3, NULL, NULL, 1),
  (120, 23,  '编辑供应商',   'supplier:edit',    3, NULL, NULL, 1),
  (130, 24,  '编辑客户',     'customer:edit',    3, NULL, NULL, 1),
  (140, 31,  '新增/编辑入库单', 'inbound:edit',   3, NULL, NULL, 1),
  (141, 31,  '提交审核',     'inbound:submit',   3, NULL, NULL, 2),
  (142, 31,  '审核入库单',   'inbound:audit',    3, NULL, NULL, 3),
  (143, 31,  '冲销入库单',   'inbound:reverse',  3, NULL, NULL, 4),
  (150, 41,  '新增/编辑出库单', 'outbound:edit',  3, NULL, NULL, 1),
  (151, 41,  '提交审核',     'outbound:submit',  3, NULL, NULL, 2),
  (152, 41,  '审核出库单',   'outbound:audit',   3, NULL, NULL, 3),
  (153, 41,  '冲销出库单',   'outbound:reverse', 3, NULL, NULL, 4),
  (160, 53,  '建单/保存实盘', 'stocktake:edit',  3, NULL, NULL, 1),
  (161, 53,  '确认调整',     'stocktake:audit',  3, NULL, NULL, 2),
  (170, 52,  '处理预警',     'alert:handle',     3, NULL, NULL, 1),
  (171, 52,  '手动扫描',     'alert:scan',       3, NULL, NULL, 2),
  (180, 71,  '编辑用户',     'user:edit',        3, NULL, NULL, 1),
  (181, 71,  '编辑角色权限', 'role:edit',        3, NULL, NULL, 2);

-- ---------------------------------------------------------------------
-- 5. 角色 × 权限（严格照 site-spec §2.2 权限矩阵，答辩可逐行对照）
-- ---------------------------------------------------------------------

-- ADMIN：全部（`log:view` 已随 D44 删除，不插；操作日志无菜单也无权限码）
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 1, id FROM sys_permission;

-- WAREHOUSE 仓管员
-- 商品/分类：商品可增删改查、分类只读；供应商可编辑；客户不可见
-- 入库：可建单提交，不可审核、不可冲销（审核与冲销仅 ADMIN）
-- 出库：可审核，但不可建单、不可冲销
-- 盘点：可建单，不可确认调整（D19 盘点审核仅 ADMIN）
-- 预警：可看、可处理（**不含 `alert:scan` 手动扫描**——D50 裁定仓管只「查看/处理」，
--       扫描由 ADMIN 或 StockAlertJob 定时触发；D62 补上这处落地漏洞）
-- 报表：销量只读，利润不可见
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 2, id FROM sys_permission WHERE perm_code IN (
  'dashboard:view',
  'product:list','product:create','product:update','product:delete',
  'category:list',
  'supplier:list','supplier:edit',
  'inbound:list','inbound:edit','inbound:submit',
  'outbound:list','outbound:audit',
  'inventory:view','alert:view','alert:handle',
  'stocktake:list','stocktake:edit',
  'transaction:view',
  'report:sales'
);

-- SALES 销售员
-- 商品/分类只读；客户可编辑；供应商不可见
-- 出库：可建单提交，不可审核（制单权与审核权分离，D16）、不可冲销
-- 无盘点、无流水、无利润报表（D10）
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 3, id FROM sys_permission WHERE perm_code IN (
  'dashboard:view',
  'product:list',
  'category:list',
  'customer:list','customer:edit',
  'outbound:list','outbound:edit','outbound:submit',
  'inventory:view','alert:view',
  'report:sales'
);

-- ---------------------------------------------------------------------
-- 6. 校验（执行后人工核对）
--
-- ⚠ 两个口径别混（D62）：
--   ① 本表行数 = 「授权了多少条」（ADMIN 含 6 个目录型 dir:*）
--   ② 登录响应 permissions[] = 「前端拿到多少条」（D50 过滤 perm_type=1，不含 dir:*）
-- 对本脚本而言（库表口径）：
--   ADMIN     应 = 权限表总行数（`SELECT COUNT(*) FROM sys_permission`，含 6 个目录）
--   WAREHOUSE 应 = 20（D62 删除 alert:scan 后；原 21 已按 D36 点名作废）
--   SALES     应 = 11
-- 重启后端后，接口口径应为 ADMIN 34 / WAREHOUSE 20 / SALES 11。
-- ---------------------------------------------------------------------
SELECT r.role_code, COUNT(rp.permission_id) AS perm_count
FROM sys_role r LEFT JOIN sys_role_permission rp ON rp.role_id = r.id
GROUP BY r.role_code ORDER BY r.id;

-- 反向验收 R-9：本查询必须返回 0 行（导航不得有操作日志入口）
SELECT id, perm_name, perm_code, perm_type FROM sys_permission
WHERE perm_code = 'log:view';
-- ⚠ 原写法带 `perm_type = 2` 限定，只能查到菜单型；log:view 是按钮型(3)，
--    导致这条验收「0 行」是**假通过**——它没有真正证明权限码已清除。已改为不限类型。
