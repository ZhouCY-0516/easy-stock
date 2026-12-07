package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.aspect.Log;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.dto.AlertHandleDTO;
import com.easystock.domain.entity.BaseProduct;
import com.easystock.domain.entity.InvStock;
import com.easystock.domain.entity.StockAlertRecord;
import com.easystock.domain.enums.AlertTypeEnum;
import com.easystock.domain.vo.AlertScanVO;
import com.easystock.domain.vo.AlertVO;
import com.easystock.mapper.BaseProductMapper;
import com.easystock.mapper.InvStockMapper;
import com.easystock.mapper.StockAlertRecordMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.AlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 库存预警服务实现（{@code #54}–{@code #56}）。
 *
 * <p><b>缺口由后端算好下发</b>（开发约定第 7 条）：{@code diffQuantity} 是
 * 「阈值 − 当前」或「当前 − 上限」，前端只负责标红，不做减法。
 * 演示链路 13 / 阈值 20 → 缺口 **7**，由 {@link #scan()} 直接写入记录表。
 *
 * <p><b>去重</b>：同一商品 + 同一预警类型，只要还有未处理记录就不再新增——
 * 答辩现场连点两次「手动扫描」不会把同一条预警刷成两条。
 */
@Service
@RequiredArgsConstructor
public class AlertServiceImpl implements AlertService {

    private static final int QTY_SCALE = 3;

    private final StockAlertRecordMapper stockAlertRecordMapper;
    private final BaseProductMapper baseProductMapper;
    private final InvStockMapper invStockMapper;

    @Override
    @RequirePermission("alert:view")
    public PageResult<AlertVO> listAlerts(PageQuery pageQuery, String statusCsv,
                                          String alertTypeCsv, String keyword) {
        List<Integer> statuses = ParamUtil.parseCsvInts(statusCsv, "处理状态", 0, 1);
        List<String> alertTypes = parseAlertTypes(alertTypeCsv);
        IPage<AlertVO> page = stockAlertRecordMapper.selectAlertPage(
                pageQuery.toPage(), statuses, alertTypes,
                StringUtils.hasText(keyword) ? keyword.trim() : null);
        return PageResult.of(page);
    }

    @Override
    @Log(module = "库存预警", operation = "处理预警")
    @RequirePermission("alert:handle")
    @Transactional(rollbackFor = Exception.class)
    public void handleAlert(Long id, AlertHandleDTO dto) {
        StockAlertRecord record = stockAlertRecordMapper.selectById(id);
        if (record == null) {
            throw BizException.notFound("预警记录不存在");
        }
        if (!Integer.valueOf(0).equals(record.getStatus())) {
            throw BizException.conflict("预警已处理，请勿重复处理");
        }
        if (stockAlertRecordMapper.handle(id, dto.getHandleRemark().trim(), UserContext.getUserId()) == 0) {
            throw BizException.conflict("预警已被其他人处理，请刷新后重试");
        }
    }

    @Override
    @Log(module = "库存预警", operation = "手动扫描库存预警")
    @RequirePermission("alert:scan")
    public AlertScanVO scanByApi() {
        return scan();
    }

    /** 手动接口与 {@code StockAlertJob} 共用的扫描实现（本方法无权限注解）。 */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public AlertScanVO scan() {
        List<BaseProduct> products = baseProductMapper.selectList(
                new LambdaQueryWrapper<BaseProduct>().eq(BaseProduct::getStatus, 1));
        int added = 0;
        if (products != null) {
            for (BaseProduct product : products) {
                InvStock stock = invStockMapper.selectOne(new LambdaQueryWrapper<InvStock>()
                        .eq(InvStock::getProductId, product.getId()));
                BigDecimal quantity = stock == null || stock.getQuantity() == null
                        ? BigDecimal.ZERO.setScale(QTY_SCALE, RoundingMode.UNNECESSARY)
                        : stock.getQuantity();
                BigDecimal min = nvl(product.getMinStock());
                BigDecimal max = nvl(product.getMaxStock());

                String alertType = null;
                BigDecimal gap = null;
                if (quantity.compareTo(min) < 0) {
                    alertType = AlertTypeEnum.LOW.getCode();
                    gap = min.subtract(quantity);
                } else if (max.compareTo(BigDecimal.ZERO) > 0 && quantity.compareTo(max) > 0) {
                    alertType = AlertTypeEnum.HIGH.getCode();
                    gap = quantity.subtract(max);
                }
                if (alertType == null) {
                    continue;
                }

                // 未处理记录去重：已处理过的同类预警允许再次产生（说明问题复发了）
                Long exists = stockAlertRecordMapper.selectCount(new LambdaQueryWrapper<StockAlertRecord>()
                        .eq(StockAlertRecord::getProductId, product.getId())
                        .eq(StockAlertRecord::getAlertType, alertType)
                        .eq(StockAlertRecord::getStatus, 0));
                if (exists != null && exists > 0) {
                    continue;
                }

                StockAlertRecord record = new StockAlertRecord();
                record.setProductId(product.getId());
                record.setProductName(product.getProductName());
                record.setAlertType(alertType);
                record.setCurrentQuantity(quantity.setScale(QTY_SCALE, RoundingMode.HALF_UP));
                record.setMinStock(min.setScale(QTY_SCALE, RoundingMode.HALF_UP));
                record.setMaxStock(max.setScale(QTY_SCALE, RoundingMode.HALF_UP));
                // 缺口由后端一次性算好（D32 / 开发约定第 7 条）
                record.setDiffQuantity(gap.setScale(QTY_SCALE, RoundingMode.HALF_UP));
                record.setStatus(0);
                stockAlertRecordMapper.insert(record);
                added++;
            }
        }
        AlertScanVO result = new AlertScanVO();
        result.setScanned(products == null ? 0 : products.size());
        result.setAdded(added);
        return result;
    }

    private List<String> parseAlertTypes(String csv) {
        if (!StringUtils.hasText(csv)) {
            return null;
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String part : csv.split(",")) {
            String code = part.trim();
            if (code.isEmpty()) {
                continue;
            }
            AlertTypeEnum type = AlertTypeEnum.of(code);
            if (type == null) {
                throw BizException.badRequest("预警类型不合法");
            }
            codes.add(type.getCode());
        }
        return codes.isEmpty() ? null : new ArrayList<>(codes);
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
