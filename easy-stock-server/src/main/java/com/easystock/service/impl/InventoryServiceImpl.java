package com.easystock.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.common.BizException;
import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.domain.vo.StockVO;
import com.easystock.domain.vo.TransactionVO;
import com.easystock.domain.enums.BizTypeEnum;
import com.easystock.mapper.InvTransactionMapper;
import com.easystock.mapper.InventoryMapper;
import com.easystock.security.RequirePermission;
import com.easystock.security.UserContext;
import com.easystock.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 实时库存 / 库存流水服务实现（{@code #52} / {@code #53}）。 */
@Service
@RequiredArgsConstructor
public class InventoryServiceImpl implements InventoryService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final InventoryMapper inventoryMapper;

    private final InvTransactionMapper invTransactionMapper;

    @Override
    @RequirePermission("inventory:view")
    public PageResult<StockVO> listStocks(PageQuery pageQuery, String categoryId,
                                          String keyword, String alertOnly) {
        Long category = StringUtils.hasText(categoryId)
                ? ParamUtil.parseId(categoryId, "分类 id") : null;
        boolean onlyAlert = parseBoolean(alertOnly);

        IPage<StockVO> page = inventoryMapper.selectStockPage(
                pageQuery.toPage(), category,
                StringUtils.hasText(keyword) ? keyword.trim() : null, onlyAlert);

        // D45：成本只对 SALES 隐藏。WAREHOUSE 是仓管核心作业页，必须看得到均价与总值。
        boolean hideCost = "SALES".equals(UserContext.getRoleCode());
        if (hideCost) {
            for (StockVO vo : page.getRecords()) {
                vo.setAvgCost(null);
                vo.setTotalAmount(null);
            }
        }
        return PageResult.of(page);
    }

    @Override
    @RequirePermission("transaction:view")
    public PageResult<TransactionVO> listTransactions(PageQuery pageQuery, String productId,
                                                      String bizTypeCsv, String startDate,
                                                      String endDate) {
        Long product = StringUtils.hasText(productId)
                ? ParamUtil.parseId(productId, "商品 id") : null;
        List<String> bizTypes = parseBizTypes(bizTypeCsv);
        LocalDate start = parseOptionalDay(startDate, "开始日期");
        LocalDate end = parseOptionalDay(endDate, "结束日期");
        if (start != null && end != null && start.isAfter(end)) {
            throw BizException.badRequest("开始日期不能晚于结束日期");
        }
        LocalDateTime startTime = start == null ? null : start.atStartOfDay();
        LocalDateTime endTime = end == null ? null : end.atTime(LocalTime.MAX);

        IPage<TransactionVO> page = invTransactionMapper.selectTransactionPage(
                pageQuery.toPage(), product, bizTypes, startTime, endTime);
        return PageResult.of(page);
    }

    /** alertOnly 是契约里的查询开关，非法值必须 400，不能静默当成 false。 */
    private boolean parseBoolean(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        if ("true".equalsIgnoreCase(value.trim())) {
            return true;
        }
        if ("false".equalsIgnoreCase(value.trim())) {
            return false;
        }
        throw BizException.badRequest("alertOnly 不合法");
    }

    /** 逗号多值走 BizTypeEnum 白名单，防注入也防拼错后静默查不到数据。 */
    private List<String> parseBizTypes(String csv) {
        if (!StringUtils.hasText(csv)) {
            return null;
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String part : csv.split(",")) {
            String code = part.trim();
            if (code.isEmpty()) {
                continue;
            }
            BizTypeEnum type = BizTypeEnum.of(code);
            if (type == null) {
                throw BizException.badRequest("业务类型不合法");
            }
            codes.add(type.getCode());
        }
        return codes.isEmpty() ? null : new ArrayList<>(codes);
    }

    private LocalDate parseOptionalDay(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim(), DAY);
        } catch (DateTimeParseException e) {
            throw BizException.badRequest(fieldName + "格式不正确");
        }
    }
}
