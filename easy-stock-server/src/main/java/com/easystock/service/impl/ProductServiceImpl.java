package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.ProductDTO;
import com.easystock.domain.entity.BaseCategory;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.vo.ProductOptionVO;
import com.easystock.domain.vo.ProductVO;
import com.easystock.mapper.BaseCategoryMapper;
import com.easystock.mapper.BaseProductMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

/**
 * 商品服务实现 —— {@code #11}–{@code #16}。
 *
 * <p><b>权限注解标在实现类方法上</b>（M1 口径）：查 {@code product:list}、
 * 增 {@code product:create}、改 {@code product:update}、删 {@code product:delete}。
 *
 * <p><b>三个派生字段全部由后端算</b>（{@code categoryName} 联表 / {@code quantity} 联库存 /
 * {@code alertFlag} 比对阈值），前端不做二次计算 —— 与 D22（状态文案后端下发）、
 * D32（缺口数字后端下发）同一条原则：<b>业务结论不下放给客户端</b>。
 *
 * <p><b>{@code alertFlag} 与 {@code alertOnly} 同源</b>：两者都来自
 * {@code BaseProductMapper.xml} 里的 {@code AlertExpr} 片段 ——
 * 标记是它，过滤条件也是它（{@code AlertExpr != 'NORMAL'}）。
 * 这样「过滤出来的行 alertFlag 必不是 NORMAL」是结构上成立的，不靠两处代码同步；
 * 且过滤发生在 SQL 层，{@code total} 与实际条数一致（内存过滤会让两者打架）。
 *
 * <p><b>D54（商业敏感字段）</b>：{@code roleCode == "SALES"} 时 {@code purchasePrice}
 * 下发 {@code null}（字段保留、值置空），涉及 {@code #11} / {@code #12} / {@code #13}。
 * 角色取自 {@link UserContext}（登录态），不从请求参数取。
 *
 * <p><b>精度纪律</b>：所有 {@code BigDecimal} 只做比较、<b>不做 {@code setScale}</b>。
 * 库里 {@code decimal(14,3)} / {@code decimal(12,2)} 存几位就下发几位，
 * 强行改精度会让页面数字与库值对不上（演示现场最容易被抓的点）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    /** D54：该角色的参考进货价不下发。 */
    private static final String ROLE_CODE_SALES = "SALES";

    private final BaseProductMapper baseProductMapper;

    private final BaseCategoryMapper baseCategoryMapper;

    // ==================== #11 分页列表 ====================

    @Override
    @RequirePermission("product:list")
    public PageResult<ProductVO> listProducts(PageQuery pageQuery,
                                              String categoryId,
                                              String keyword,
                                              String statusCsv,
                                              Boolean alertOnly) {
        Long categoryIdValue = StringUtils.hasText(categoryId)
                ? ParamUtil.parseId(categoryId, "分类 id")
                : null;
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "商品状态", 0, 1);

        Page<ProductVO> page = pageQuery.toPage();
        IPage<ProductVO> paged = baseProductMapper.selectProductPage(
                page,
                categoryIdValue,
                StringUtils.hasText(keyword) ? keyword.trim() : null,
                statuses,
                Boolean.TRUE.equals(alertOnly));

        // D54：SALES 不下发参考进货价（alertFlag 已由 SQL 的 AlertExpr 算好并映射进 VO）
        paged.getRecords().forEach(this::maskSensitivePrice);

        PageResult<ProductVO> result = new PageResult<>();
        result.setRecords(paged.getRecords());
        result.setTotal((int) paged.getTotal());  // PageResult.total 是 int，见该字段注释（D47 只保护 ID）
        result.setPageNum((int) paged.getCurrent());
        result.setPageSize((int) paged.getSize());
        result.setPages((int) paged.getPages());
        return result;
    }

    // ==================== #12 下拉选项 ====================

    @Override
    @RequirePermission("product:list")
    public List<ProductOptionVO> listProductOptions(String keyword) {
        List<ProductOptionVO> list = baseProductMapper.selectProductOptions(
                StringUtils.hasText(keyword) ? keyword.trim() : null);
        if (list == null) {
            return Collections.emptyList();
        }
        // D54：下拉同样不下发参考进货价
        if (isSales()) {
            list.forEach(vo -> vo.setPurchasePrice(null));
        }
        return list;
    }

    // ==================== #13 详情 ====================

    @Override
    @RequirePermission("product:list")
    public ProductVO getProduct(Long id) {
        ProductVO vo = baseProductMapper.selectProductVOById(id);
        if (vo == null) {
            throw BizException.notFound("商品不存在或已被删除");
        }
        maskSensitivePrice(vo);
        return vo;
    }

    // ==================== #14 新增 ====================

    @Override
    @Log(module = "商品管理", operation = "新增商品")
    @RequirePermission("product:create")
    @Transactional(rollbackFor = Exception.class)
    public Long createProduct(ProductDTO dto) {
        String productCode = dto.getProductCode().trim();
        assertCodeAvailable(productCode, null);

        Long categoryId = ParamUtil.parseId(dto.getCategoryId(), "商品分类");
        assertCategoryExists(categoryId);

        BaseProduct entity = new BaseProduct();
        fillEntity(entity, dto, categoryId);
        baseProductMapper.insert(entity);

        // 契约 #14：新增成功后同步在 inv_stock 插入 quantity=0 的库存记录。
        // 不写这条，实时库存页会漏掉该商品（列表由 inv_stock 驱动），
        // 且后续入库过账没有可 UPDATE 的目标行。
        baseProductMapper.insertZeroStock(entity.getId());
        return entity.getId();
    }

    // ==================== #15 修改 ====================

    @Override
    @Log(module = "商品管理", operation = "修改商品")
    @RequirePermission("product:update")
    @Transactional(rollbackFor = Exception.class)
    public void updateProduct(Long id, ProductDTO dto) {
        BaseProduct entity = baseProductMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("商品不存在或已被删除");
        }
        String productCode = dto.getProductCode().trim();
        assertCodeAvailable(productCode, id);

        Long categoryId = ParamUtil.parseId(dto.getCategoryId(), "商品分类");
        assertCategoryExists(categoryId);

        fillEntity(entity, dto, categoryId);
        baseProductMapper.updateById(entity);
        // 注意：不碰 inv_stock。改阈值只影响下一次预警扫描的判定，不动账面库存。
    }

    // ==================== #16 删除 ====================

    @Override
    @Log(module = "商品管理", operation = "删除商品")
    @RequirePermission("product:delete")
    @Transactional(rollbackFor = Exception.class)
    public void deleteProduct(Long id) {
        BaseProduct entity = baseProductMapper.selectById(id);
        if (entity == null) {
            throw BizException.notFound("商品不存在或已被删除");
        }
        long orderItems = baseProductMapper.countOrderItemsByProductId(id);
        if (orderItems > 0) {
            // 删了会让历史单据失去商品快照来源，引导改「停售」
            throw BizException.conflict(
                    "该商品已存在 " + orderItems + " 条历史单据明细，不能删除，可改为「停售」");
        }
        baseProductMapper.deleteById(id);
    }

    // ==================== 私有 ====================

    /** DTO → 实体。价格与阈值原样写入，不做 setScale。 */
    private void fillEntity(BaseProduct entity, ProductDTO dto, Long categoryId) {
        entity.setCategoryId(categoryId);
        entity.setProductCode(dto.getProductCode().trim());
        entity.setProductName(dto.getProductName().trim());
        entity.setSpec(blankToNull(dto.getSpec()));
        entity.setUnit(dto.getUnit().trim());
        entity.setPurchasePrice(dto.getPurchasePrice());
        entity.setSalePrice(dto.getSalePrice());
        entity.setMinStock(dto.getMinStock());
        entity.setMaxStock(dto.getMaxStock() == null ? BigDecimal.ZERO : dto.getMaxStock());
        entity.setBarcode(blankToNull(dto.getBarcode()));
        entity.setImageUrl(blankToNull(dto.getImageUrl()));
        entity.setStatus(dto.getStatus() == null ? 1 : normalizeStatus(dto.getStatus()));
        entity.setRemark(blankToNull(dto.getRemark()));
    }

    /**
     * D54：销售员看不到参考进货价 —— 置 {@code null}（<b>字段保留</b>，不省略、不兜底 0）。
     *
     * <p>为什么是 null 而不是删字段：前端拿到 null 就知道「该隐藏」，拿到「字段不存在」
     * 只能靠 {@code in} 判断，两种写法一多就会漏；null 是显式的「无权查看」信号。
     *
     * <p>为什么角色从 {@link UserContext} 取：请求参数可以伪造，
     * 把「谁能看进价」交到客户端手里等于没做权限。
     *
     * <p><b>只裁 {@code purchasePrice}</b>：{@code salePrice} / {@code minStock} /
     * {@code maxStock} / {@code quantity} 一律照常下发（销售员开单要用）。
     */
    private void maskSensitivePrice(ProductVO vo) {
        if (vo != null && isSales()) {
            vo.setPurchasePrice(null);
        }
    }

    private boolean isSales() {
        return ROLE_CODE_SALES.equals(UserContext.getRoleCode());
    }

    /** 分类必须真实存在且未删除。 */
    private void assertCategoryExists(Long categoryId) {
        BaseCategory category = baseCategoryMapper.selectById(categoryId);
        if (category == null) {
            throw BizException.badRequest("所选商品分类不存在");
        }
    }

    /** 编码唯一（含已删除行 —— 唯一索引跨 del_flag 生效）。 */
    private void assertCodeAvailable(String productCode, Long excludeId) {
        long count = baseProductMapper.countByCodeIncludingDeleted(productCode);
        if (count == 0) {
            return;
        }
        if (excludeId != null) {
            BaseProduct existing = baseProductMapper.selectOne(
                    new LambdaQueryWrapper<BaseProduct>().eq(BaseProduct::getProductCode, productCode));
            if (existing != null && excludeId.equals(existing.getId())) {
                return;
            }
        }
        throw BizException.conflict("商品编码「" + productCode + "」已存在，请更换");
    }

    private int normalizeStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw BizException.badRequest("状态值只能为 0（停售）或 1（在售）");
        }
        return status;
    }

    private String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
