package com.easystock.controller;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.common.ParamUtil;
import com.easystock.common.Result;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.InboundDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.vo.InboundVO;
import com.easystock.service.InboundOrderService;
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
 * 采购入库单接口 —— {@code /api/inbound-orders}（{@code #29}–{@code #36}）。
 *
 * <p>{@code #36 冲销}在 M5 补齐，与出库冲销 {@code #44} 共用 D17 的逆运算口径。
 *
 * <p>权限注解标在 {@code InboundOrderServiceImpl} 上，这里不重复标注（闸门只需一处）。
 */
@Tag(name = "采购入库单", description = "入库单 8 个接口（#29–#36）：草稿 → 待审核 → 已完成 → 已冲销，审核通过即加库存")
@RestController
@RequestMapping("/api/inbound-orders")
@RequiredArgsConstructor
public class InboundOrderController {

    private final InboundOrderService inboundOrderService;

    /** {@code #29} 入库单分页列表（不含明细；status 支持逗号多值）。 */
    @Operation(summary = "#29 入库单分页列表",
            description = "status 支持逗号分隔多值（如 1,2）；keyword 匹配单号或商品名；"
                    + "startDate / endDate 按【单据日期】过滤。列表不含 items（恒 null）。需要权限 inbound:list。")
    @GetMapping
    public Result<PageResult<InboundVO>> list(PageQuery pageQuery,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String supplierId,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        return Result.ok(inboundOrderService.listInboundOrders(
                pageQuery, status, supplierId, keyword, startDate, endDate));
    }

    /** {@code #30} 入库单详情（含 items 明细）。 */
    @Operation(summary = "#30 入库单详情", description = "返回完整 items 明细。需要权限 inbound:list。")
    @GetMapping("/{id}")
    public Result<InboundVO> detail(@PathVariable("id") String id) {
        return Result.ok(inboundOrderService.getInboundOrder(ParamUtil.parseId(id, "入库单 id")));
    }

    /** {@code #31} 新建入库单（落草稿）。 */
    @Operation(summary = "#31 新建入库单",
            description = "状态落库为 0 草稿；明细至少 1 条，数量 > 0、单价 >= 0（D21）。需要权限 inbound:edit。")
    @PostMapping
    public Result<Long> create(@Valid @RequestBody InboundDTO dto) {
        return Result.ok(inboundOrderService.createInboundOrder(dto));
    }

    /** {@code #32} 修改入库单（仅草稿）。 */
    @Operation(summary = "#32 修改入库单",
            description = "仅 status=0 草稿可改，非草稿返回 409；明细整体替换（明细 id 会变）。需要权限 inbound:edit。")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id, @Valid @RequestBody InboundDTO dto) {
        inboundOrderService.updateInboundOrder(ParamUtil.parseId(id, "入库单 id"), dto);
        return Result.ok();
    }

    /** {@code #33} 删除入库单（仅草稿，逻辑删除）。 */
    @Operation(summary = "#33 删除入库单",
            description = "仅 status=0 草稿可删，非草稿返回 409。需要权限 inbound:edit。")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        inboundOrderService.deleteInboundOrder(ParamUtil.parseId(id, "入库单 id"));
        return Result.ok();
    }

    /** {@code #34} 提交审核（草稿 → 待审核）。 */
    @Operation(summary = "#34 提交入库单",
            description = "状态 0 → 1；非草稿返回 409。需要权限 inbound:submit（与出库 #42 对齐，独立于 inbound:edit）。")
    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable("id") String id) {
        inboundOrderService.submitInboundOrder(ParamUtil.parseId(id, "入库单 id"));
        return Result.ok();
    }

    /** {@code #35} 审核 / 驳回。 */
    @Operation(summary = "#35 审核入库单",
            description = "pass=true：1 → 2 并在同一事务内加库存 + 重算移动加权平均 + 写 inv_transaction；"
                    + "pass=false：1 → 0，remark（驳回意见）必填。制单人不能审核自己的单（409）。"
                    + "非待审核态返回 409。需要权限 inbound:audit。")
    @PostMapping("/{id}/audit")
    public Result<Void> audit(@PathVariable("id") String id, @Valid @RequestBody AuditDTO dto) {
        inboundOrderService.auditInboundOrder(ParamUtil.parseId(id, "入库单 id"), dto);
        return Result.ok();
    }

    /** {@code #36} 冲销入库单。 */
    @Operation(summary = "#36 冲销入库单",
            description = "2 已完成 → 3 已冲销，同一事务内按逆运算回滚库存并写 REVERSE 流水"
                    + "（quantity = -q、amount = 写库前后 total_amount 差值）。"
                    + "库存不足回滚时返回 409「冲销将导致库存为负，请先处理相关出库单据」，"
                    + "库存保持原值、不写流水、原单仍为已完成（BR-RV-03）。"
                    + "期间被其它单据改动过时返回 409「单据数据异常，冲销已终止，请联系管理员核查（差异 X.XXXX）」（BR-RV-07）。"
                    + "非已完成态返回 409。reason 原样写入 audit_remark（覆盖原审核意见）。需要权限 inbound:reverse。")
    @PostMapping("/{id}/reverse")
    public Result<Void> reverse(@PathVariable("id") String id, @Valid @RequestBody ReverseDTO dto) {
        inboundOrderService.reverseInboundOrder(ParamUtil.parseId(id, "入库单 id"), dto);
        return Result.ok();
    }
}
