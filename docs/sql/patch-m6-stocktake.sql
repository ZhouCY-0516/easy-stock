-- =====================================================================
-- 存易通 EasyStock · M6 增量补丁（在现有 easy_stock 库上执行，不 DROP、不丢数据）
-- 用途：给统一单据主表 biz_order 增加「盘点分类」一列。
-- 执行：mysql -u root -p easy_stock < docs/sql/patch-m6-stocktake.sql
-- 幂等：MySQL 8.0 的 ADD COLUMN 不支持 IF NOT EXISTS。执行前先跑下面的检查查询，
--       若返回 1 行说明列已存在，直接跳过 ALTER（重复执行会报 1060 Duplicate column）。
-- =====================================================================

-- 前置检查：返回 1 行 = 已打过补丁；0 行 = 需要执行下面的 ALTER。
SELECT COUNT(*) AS category_column_exists
  FROM information_schema.columns
 WHERE table_schema = 'easy_stock'
   AND table_name = 'biz_order'
   AND column_name = 'category_id';

ALTER TABLE biz_order
  ADD COLUMN category_id BIGINT DEFAULT NULL COMMENT '盘点分类（仅 STOCKTAKE；全盘为 NULL）'
  AFTER source_order_id;

-- 为什么不新建盘点主表 / 明细表：
--   site-spec §4（14 张表）、schema.sql 的 order_type INBOUND/OUTBOUND/STOCKTAKE、
--   biz_order_item 的 book_quantity / diff_quantity、openapi 的 StocktakeVO
--   「来源 biz_order + biz_order_item」四处口径一致：盘点复用统一单据模型（D6）。
--   另建两张表会造成接口写 biz_order、盘点表永远空着的双写陷阱。
--   唯一缺的是「按分类盘点后详情回显分类」无处存，故只补这一列。
--
-- 验收：SELECT id, order_type, category_id FROM biz_order WHERE order_type = 'STOCKTAKE';
--      新建盘点单后该列应回显建单时选择的分类 id；全盘为 NULL。
