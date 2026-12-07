package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.OutboundDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.vo.OutboundVO;
import com.easystock.service.OutboundOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 销售出库单接口 —— {@code /api/outbound-orders}（{@code #37}–{@code #44}）。
 *
 * <p>{@code #44 冲销}在 M5 补齐，与入库冲销（{@code #36}）共用 D17 的逆运算口径；
 * 但出库冲销<b>加回库存、不重算均价</b>，且没有负库存闸门。
 *
 * <p>权限注解标在 {@code OutboundOrderServiceImpl} 上，这里不重复标注（闸门只需一处）。
 * 出库的权限划分与入库不同：{@code outbound:submit} 是独立权限码（不复用 edit），
 * {@code outbound:audit} 归 ADMIN + <b>WAREHOUSE</b>（销售开单、仓管审单），
 * {@code outbound:reverse} 仅 ADMIN。
 */
@Tag(name = "销售出库单", description = "出库单 8 个接口（#37–#44）：草稿 → 待审核 → 已完成 → 已冲销，审核通过即扣库存（防超卖 CAS）")
@RestController
@RequestMapping("/api/outbound-orders")
@RequiredArgsConstructor
public class OutboundOrderController {

    private final OutboundOrderService outboundOrderService;

    /** {@code #37} 出库单分页列表（不含明细；status 支持逗号多值）。 */
    @Operation(summary = "#37 出库单分页列表",
            description = "status 支持逗号分隔多值（如 1,2）；keyword 匹配单号或商品名；"
                    + "customerId 按客户过滤；startDate / endDate 按【单据日期】过滤。"
                    + "列表不含 items（恒 null）；costAmount / grossProfit 仅 ADMIN 返回，其余 null。"
                    + "需要权限 outbound:list。")
    @GetMapping
    public Result<PageResult<OutboundVO>> list(PageQuery pageQuery,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String customerId,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String startDate,
                                               @RequestParam(required = false) String endDate) {
        return Result.ok(outboundOrderService.listOutboundOrders(
                pageQuery, status, customerId, keyword, startDate, endDate));
    }

    /** {@code #38} 出库单详情（含 items 明细与 unitCost 成本快照）。 */
    @Operation(summary = "#38 出库单详情",
            description = "返回完整 items 明细（含 unitCost 结存均价快照，仅 ADMIN；其余角色 null）。"
                    + "需要权限 outbound:list。")
    @GetMapping("/{id}")
    public Result<OutboundVO> detail(@PathVariable("id") String id) {
        return Result.ok(outboundOrderService.getOutboundOrder(ParamUtil.parseId(id, "出库单 id")));
    }

    /** {@code #39} 新建出库单（落草稿）。 */
    @Operation(summary = "#39 新建出库单",
            description = "状态落库为 0 草稿；明细至少 1 条，数量 > 0、单价 >= 0（D21）。"
                    + "单价默认取商品 salePrice 由前端带出。不校验库存（D29）。需要权限 outbound:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody OutboundDTO dto) {
        return Result.ok(outboundOrderService.createOutboundOrder(dto));
    }

    /** {@code #40} 修改出库单（仅草稿）。 */
    @Operation(summary = "#40 修改出库单",
            description = "仅 status=0 草稿可改，非草稿返回 409；明细整体替换（明细 id 会变）。"
                    + "需要权限 outbound:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody OutboundDTO dto) {
        outboundOrderService.updateOutboundOrder(ParamUtil.parseId(id, "出库单 id"), dto);
        return Result.ok();
    }

    /** {@code #41} 删除出库单（仅草稿，逻辑删除）。 */
    @Operation(summary = "#41 删除出库单",
            description = "仅 status=0 草稿可删，非草稿返回 409。需要权限 outbound:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        outboundOrderService.deleteOutboundOrder(ParamUtil.parseId(id, "出库单 id"));
        return Result.ok();
    }

    /** {@code #42} 提交审核（草稿 → 待审核）。 */
    @Operation(summary = "#42 提交出库单",
            description = "状态 0 → 1；非草稿返回 409。提交不校验库存（D29）。需要权限 outbound:submit。")
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable("id") String id) {
        outboundOrderService.submitOutboundOrder(ParamUtil.parseId(id, "出库单 id"));
        return Result.ok();
    }

    /** {@code #43} 审核 / 驳回。 */
    @Operation(summary = "#43 审核出库单",
            description = "pass=true：1 → 2，在同一事务内用条件 UPDATE 扣库存"
                    + "（quantity >= q AND version = ?，影响 0 行即 409 并整单回滚）、"
                    + "抄 inv_stock.avg_cost 作 unitCost 快照、写 inv_transaction（biz_type=OUTBOUND，quantity=-q），"
                    + "并回写 costAmount / grossProfit。"
                    + "pass=false：1 → 0，remark（驳回意见）必填。制单人不能审核自己的单（409）。"
                    + "需要权限 outbound:audit。")
    @PostMapping("/{id}/audit")
    public Result<Void> audit(@PathVariable("id") String id, @Valid @RequestBody AuditDTO dto) {
        outboundOrderService.auditOutboundOrder(ParamUtil.parseId(id, "出库单 id"), dto);
        return Result.ok();
    }

    /** {@code #44} 冲销出库单。 */
    @Operation(summary = "#44 冲销出库单",
            description = "2 已完成 → 3 已冲销，同一事务内按逆运算加回库存并写 REVERSE 流水"
                    + "（quantity = +q、amount = 写库前后 total_amount 差值），"
                    + "avg_cost 不变（BR-RV-02），total_amount 按 quantity × avg_cost 派生。"
                    + "期间被其它单据改动过时返回 409「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」（BR-RV-07）。"
                    + "非已完成态返回 409。reason 原样写入 audit_remark（覆盖原审核意见）。需要权限 outbound:reverse。")
    @PostMapping("/{id}/reverse")
    public Result<Void> reverse(@PathVariable("id") String id, @Valid @RequestBody ReverseDTO dto) {
        outboundOrderService.reverseOutboundOrder(ParamUtil.parseId(id, "出库单 id"), dto);
        return Result.ok();
    }
}
