-- =====================================================================
-- 存易通 EasyStock · 建表脚本（14 张表）
-- 依据：docs/site-spec.md §4（字段级唯一事实来源）+ docs/database-design.md §五/§六
-- 执行：mysql -u root -p < docs/sql/schema.sql
-- ⚠⚠ 第 9 行会 DROP DATABASE easy_stock——整个库连同全部数据一起删。
--    只在「首次建库」或「故意重置演示库」时执行，且重置前先确认没有要保留的数据；
--    日常清空业务数据请用「页面删除 / TRUNCATE 业务表」，不要重跑本脚本（D60）。
-- 约定：InnoDB / utf8mb4 / 逻辑删除 del_flag / 成本类单价 4 位 / 数量 3 位
-- 注意：本脚本只建结构，不含任何数据；引导数据见同目录 data.sql
-- =====================================================================

DROP DATABASE IF EXISTS easy_stock;
CREATE DATABASE easy_stock DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE easy_stock;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ---------------------------------------------------------------------
-- 一、权限域（4 张）
-- ---------------------------------------------------------------------

-- 1) 角色表（先建，sys_user 引用其 id）
CREATE TABLE sys_role (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  role_code   VARCHAR(30)  NOT NULL COMMENT '角色码 ADMIN/WAREHOUSE/SALES，代码判断依据',
  role_name   VARCHAR(50)  NOT NULL COMMENT '角色名',
  description VARCHAR(200) DEFAULT NULL COMMENT '角色描述',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  del_flag    TINYINT      NOT NULL DEFAULT 0 COMMENT '1已删除',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '角色表';

-- 2) 权限（菜单 + 按钮）表
CREATE TABLE sys_permission (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '父级，0 为顶级',
  perm_name   VARCHAR(50)  NOT NULL COMMENT '名称，如 商品管理 / 审核出库单',
  perm_code   VARCHAR(100) NOT NULL COMMENT '权限标识，见 site-spec §5.2',
  perm_type   TINYINT      NOT NULL DEFAULT 2 COMMENT '1目录 2菜单 3按钮',
  path        VARCHAR(200) DEFAULT NULL COMMENT '前端路由，目录与按钮为空',
  icon        VARCHAR(50)  DEFAULT NULL COMMENT 'Element Plus 图标名',
  sort        INT          NOT NULL DEFAULT 0 COMMENT '同级排序',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_perm_code (perm_code),
  KEY idx_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '权限（菜单+按钮）表';

-- 3) 角色权限关联表（物理外键：关联表强约束）
CREATE TABLE sys_role_permission (
  id            BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  role_id       BIGINT NOT NULL COMMENT '角色ID',
  permission_id BIGINT NOT NULL COMMENT '权限ID',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_perm (role_id, permission_id),
  KEY idx_permission (permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
  CONSTRAINT fk_rp_perm FOREIGN KEY (permission_id) REFERENCES sys_permission (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '角色权限关联表';

-- 4) 用户表
--    首个 admin 由后端启动初始化器写入（见 database-design §八 / 决策 D40），
--    因为 BCrypt 哈希无法在 SQL 里生成；本表不预置任何账号。
CREATE TABLE sys_user (
  id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
  username        VARCHAR(50) NOT NULL COMMENT '登录账号，不可重复',
  password        VARCHAR(100) NOT NULL COMMENT 'BCrypt 加密存储，明文永不返回前端',
  real_name       VARCHAR(50)  DEFAULT NULL COMMENT '姓名',
  phone           VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
  email           VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  role_id         BIGINT       DEFAULT NULL COMMENT '角色ID，单选一角色（逻辑外键）',
  status          TINYINT     NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  last_login_time DATETIME     DEFAULT NULL COMMENT '最近登录时间',
  last_login_ip   VARCHAR(50)  DEFAULT NULL COMMENT '最近登录 IP',
  create_by       BIGINT       DEFAULT NULL COMMENT '创建人',
  create_time     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  del_flag        TINYINT     NOT NULL DEFAULT 0 COMMENT '1已删除',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_role (role_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- 5) 操作日志表（只追加，无 del_flag / update_time）
--    本期只有接口与数据层，无查询页面（决策 D5 / R-9）
CREATE TABLE sys_operation_log (
  id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  user_id          BIGINT        DEFAULT NULL COMMENT '操作人ID',
  username         VARCHAR(50)   DEFAULT NULL COMMENT '操作人账号快照',
  real_name        VARCHAR(50)   DEFAULT NULL COMMENT '操作人姓名快照',
  module           VARCHAR(50)   DEFAULT NULL COMMENT '模块名，由 @Log(module=...) 写入',
  operation        VARCHAR(200)  DEFAULT NULL COMMENT '操作描述',
  request_method   VARCHAR(10)   DEFAULT NULL COMMENT 'GET/POST/PUT/DELETE',
  request_url      VARCHAR(255)  DEFAULT NULL COMMENT '请求路径',
  method_signature VARCHAR(255)  DEFAULT NULL COMMENT 'Java 方法全限定签名',
  params           VARCHAR(2000) DEFAULT NULL COMMENT '请求参数 JSON（password 脱敏为 ******）',
  ip               VARCHAR(50)   DEFAULT NULL COMMENT '来源 IP',
  user_agent       VARCHAR(500)  DEFAULT NULL COMMENT '浏览器 UA',
  cost_ms          INT           DEFAULT NULL COMMENT '耗时（毫秒）',
  success          TINYINT       NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
  error_msg        VARCHAR(2000) DEFAULT NULL COMMENT '异常堆栈摘要',
  create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  KEY idx_user (user_id),
  KEY idx_create_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '操作日志表';

-- ---------------------------------------------------------------------
-- 二、档案域（4 张）
-- ---------------------------------------------------------------------

-- 6) 商品分类表（自关联两级树）
CREATE TABLE base_category (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  parent_id     BIGINT       NOT NULL DEFAULT 0 COMMENT '父分类，0 为一级',
  category_code VARCHAR(50)  NOT NULL COMMENT '分类编码',
  category_name VARCHAR(100) NOT NULL COMMENT '分类名称',
  sort          INT          NOT NULL DEFAULT 0 COMMENT '排序',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark        VARCHAR(255) DEFAULT NULL COMMENT '备注',
  del_flag      TINYINT      NOT NULL DEFAULT 0 COMMENT '1已删除',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_category_code (category_code),
  KEY idx_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品分类表';

-- 7) 商品表（预警阈值直接放本表，不单独建规则表）
CREATE TABLE base_product (
  id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  category_id    BIGINT        DEFAULT NULL COMMENT '分类ID（逻辑外键）',
  product_code   VARCHAR(50)   NOT NULL COMMENT '商品编码',
  product_name   VARCHAR(200)  NOT NULL COMMENT '商品名称',
  spec           VARCHAR(100)  DEFAULT NULL COMMENT '规格型号',
  unit           VARCHAR(20)   DEFAULT NULL COMMENT '单位（个/箱/kg）',
  barcode        VARCHAR(50)   DEFAULT NULL COMMENT '条码',
  purchase_price DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '参考进货价（元）',
  sale_price     DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '参考销售价（元）',
  min_stock      DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '安全库存下限，低于触发 LOW 预警',
  max_stock      DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '安全库存上限，高于触发 HIGH 预警',
  status         TINYINT       NOT NULL DEFAULT 1 COMMENT '1在售 0停售（停售不可开单）',
  image_url      VARCHAR(255)  DEFAULT NULL COMMENT '商品图',
  remark         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
  del_flag       TINYINT       NOT NULL DEFAULT 0 COMMENT '1已删除',
  create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_product_code (product_code),
  KEY idx_category (category_id),
  KEY idx_product_name (product_name),
  KEY idx_barcode (barcode)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品表';

-- 8) 供应商表
CREATE TABLE base_supplier (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  supplier_code VARCHAR(50)  NOT NULL COMMENT '供应商编码',
  supplier_name VARCHAR(200) NOT NULL COMMENT '供应商名称',
  contact       VARCHAR(50)  DEFAULT NULL COMMENT '联系人',
  phone         VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
  address       VARCHAR(255) DEFAULT NULL COMMENT '地址',
  email         VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  bank_account  VARCHAR(100) DEFAULT NULL COMMENT '银行账号',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark        VARCHAR(255) DEFAULT NULL COMMENT '备注',
  del_flag      TINYINT      NOT NULL DEFAULT 0 COMMENT '1已删除',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_supplier_code (supplier_code),
  KEY idx_supplier_name (supplier_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '供应商表';

-- 9) 客户表
CREATE TABLE base_customer (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  customer_code VARCHAR(50)  NOT NULL COMMENT '客户编码',
  customer_name VARCHAR(200) NOT NULL COMMENT '客户名称',
  contact       VARCHAR(50)  DEFAULT NULL COMMENT '联系人',
  phone         VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
  address       VARCHAR(255) DEFAULT NULL COMMENT '地址',
  email         VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  level         TINYINT      DEFAULT NULL COMMENT '客户等级 1-5（可选）',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark        VARCHAR(255) DEFAULT NULL COMMENT '备注',
  del_flag      TINYINT      NOT NULL DEFAULT 0 COMMENT '1已删除',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_customer_code (customer_code),
  KEY idx_customer_name (customer_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '客户表';

-- ---------------------------------------------------------------------
-- 三、单据域（2 张 · 统一单据模型 INBOUND/OUTBOUND/STOCKTAKE 共用）
-- ---------------------------------------------------------------------

-- 10) 单据主表
CREATE TABLE biz_order (
  id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_type      VARCHAR(20)   NOT NULL COMMENT 'INBOUND 采购入库 / OUTBOUND 销售出库 / STOCKTAKE 盘点',
  order_no        VARCHAR(32)   NOT NULL COMMENT '单号 RK/CK/PD + yyyyMMdd + 6位流水',
  partner_type    VARCHAR(20)   DEFAULT NULL COMMENT 'SUPPLIER/CUSTOMER/NONE（盘点单）',
  partner_id      BIGINT        DEFAULT NULL COMMENT '往来对象ID，逻辑外键，盘点单固定 0',
  order_date      DATE          NOT NULL COMMENT '单据日期',
  total_quantity  DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '明细数量合计（冗余）',
  total_amount    DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '明细金额合计（冗余）',
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '整单优惠金额',
  payable_amount  DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '应收/应付 = total_amount - discount_amount',
  cost_amount     DECIMAL(12,2) DEFAULT NULL COMMENT '出库成本额 = Σ(quantity × unit_cost)，出库审核过账时写入（D58）；NULL = 尚未过账（草稿/待审核/驳回后），不是 0',
  gross_profit    DECIMAL(12,2) DEFAULT NULL COMMENT '毛利 = payable_amount - cost_amount，出库审核过账时写入（D58）；NULL = 尚未过账，不是 0',
  status          TINYINT       NOT NULL DEFAULT 0 COMMENT '0草稿 1待审核 2已审核 3已冲销',
  source_order_id BIGINT        DEFAULT NULL COMMENT '来源单据ID（预留，可空）',
  category_id     BIGINT        DEFAULT NULL COMMENT '盘点分类（仅 STOCKTAKE；全盘为 NULL）',
  create_by       BIGINT        DEFAULT NULL COMMENT '制单人',
  audit_by        BIGINT        DEFAULT NULL COMMENT '审核人',
  audit_time      DATETIME      DEFAULT NULL COMMENT '审核时间',
  audit_remark    VARCHAR(255)  DEFAULT NULL COMMENT '审核/驳回意见',
  remark          VARCHAR(255)  DEFAULT NULL COMMENT '备注',
  del_flag        TINYINT       NOT NULL DEFAULT 0 COMMENT '1已删除',
  create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_type_status_date (order_type, status, order_date),
  KEY idx_partner (partner_id),
  KEY idx_source_order (source_order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '单据主表（三类单据统一）';

-- 11) 单据明细表（物理外键：明细不能脱离单据存在）
CREATE TABLE biz_order_item (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  order_id      BIGINT        NOT NULL COMMENT '所属单据ID',
  product_id    BIGINT        NOT NULL COMMENT '商品ID（逻辑外键）',
  product_name  VARCHAR(200)  NOT NULL COMMENT '商品名称快照',
  spec          VARCHAR(100)  DEFAULT NULL COMMENT '规格快照（D57：与 product_name 同为历史快照，不随商品改名/改规格变化）',
  unit          VARCHAR(20)   DEFAULT NULL COMMENT '计量单位快照（D57）',
  unit_price    DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '单价（元）',
  quantity      DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '数量；盘点单存实盘数',
  amount        DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '金额 = unit_price × quantity',
  book_quantity DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '账面数，仅盘点单使用',
  diff_quantity DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '差异 = quantity - book_quantity，仅盘点单使用',
  unit_cost     DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT '结存成本单价（移动加权平均快照，D12/D23）',
  remark        VARCHAR(255)  DEFAULT NULL COMMENT '行备注',
  sort          INT           NOT NULL DEFAULT 0 COMMENT '行序',
  PRIMARY KEY (id),
  KEY idx_order (order_id),
  KEY idx_product (product_id),
  CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES biz_order (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '单据明细表';

-- ---------------------------------------------------------------------
-- 四、库存域（3 张）
-- ---------------------------------------------------------------------

-- 12) 实时库存表（一商品一行，商品建档时同步生成 quantity=0 的记录）
CREATE TABLE inv_stock (
  id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id   BIGINT        NOT NULL COMMENT '商品ID，一对一',
  quantity     DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '当前可用库存',
  avg_cost     DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT '移动加权平均成本单价（D12）',
  total_amount DECIMAL(14,4) NOT NULL DEFAULT 0.0000 COMMENT '库存总值 = quantity × avg_cost（D15）',
  version      INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本号（防超卖核心）',
  update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_product_id (product_id),
  KEY idx_update_time (update_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '实时库存表';

-- 13) 库存流水表（只追加，不修改不删除；quantity 有符号，D37）
CREATE TABLE inv_transaction (
  id              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id      BIGINT        NOT NULL COMMENT '商品ID',
  biz_type        VARCHAR(20)   NOT NULL COMMENT 'INBOUND/OUTBOUND/STOCKTAKE_PROFIT/STOCKTAKE_LOSS/REVERSE',
  biz_order_id    BIGINT        DEFAULT NULL COMMENT '关联单据ID',
  biz_order_no    VARCHAR(32)   DEFAULT NULL COMMENT '关联单据编号快照',
  quantity        DECIMAL(14,3) NOT NULL COMMENT '变动量，有符号：入库为正、出库为负、REVERSE 与原变动相反',
  before_quantity DECIMAL(14,3) NOT NULL COMMENT '变动前库存',
  after_quantity  DECIMAL(14,3) NOT NULL COMMENT '变动后库存',
  unit_cost       DECIMAL(12,4) NOT NULL DEFAULT 0.0000 COMMENT '本次变动的结存单价',
  amount          DECIMAL(14,4) NOT NULL DEFAULT 0.0000 COMMENT '本次变动金额，4 位精度与 inv_stock.total_amount 同源，保证 SUM(amount) 恒等于库存总值（D57）；页面展示 2 位',
  create_by       BIGINT        DEFAULT NULL COMMENT '操作人 = 触发库存变动的审核人（BR-51-6 / D35）',
  create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变动时间',
  PRIMARY KEY (id),
  KEY idx_product_time (product_id, create_time),
  KEY idx_biz_order (biz_order_id),
  KEY idx_create_time (create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存流水表（台账唯一真相）';

-- 14) 库存预警记录表（由定时任务写入）
CREATE TABLE stock_alert_record (
  id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  product_id       BIGINT        NOT NULL COMMENT '商品ID',
  product_name     VARCHAR(200)  DEFAULT NULL COMMENT '商品名称快照',
  alert_type       VARCHAR(10)   NOT NULL COMMENT 'LOW 低于下限 / HIGH 超过上限',
  current_quantity DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '触发时库存',
  min_stock        DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '触发时下限快照',
  max_stock        DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '触发时上限快照',
  diff_quantity    DECIMAL(14,3) NOT NULL DEFAULT 0.000 COMMENT '缺口量（缺多少/超多少）',
  status           TINYINT       NOT NULL DEFAULT 0 COMMENT '0未处理 1已处理',
  handle_remark    VARCHAR(255)  DEFAULT NULL COMMENT '处理说明',
  handle_by        BIGINT        DEFAULT NULL COMMENT '处理人',
  handle_time      DATETIME      DEFAULT NULL COMMENT '处理时间',
  create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '触发时间',
  PRIMARY KEY (id),
  KEY idx_status_time (status, create_time),
  KEY idx_product (product_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存预警记录表';

SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================================
-- 建表完成：14 张（权限域 4 + 档案域 4 + 单据域 2 + 库存域 3 + 日志域 1）
-- 下一步：mysql -u root -p easy_stock < docs/sql/data.sql
-- =====================================================================
