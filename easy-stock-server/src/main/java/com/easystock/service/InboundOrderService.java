package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.InboundDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.vo.InboundVO;

/**
 * 采购入库单服务（模块 M3 + M5 冲销）—— 对应 {@code /api/inbound-orders} 的 8 个接口（#29–#36）。
 *
 * <p>{@code #36 reverseInboundOrder} 在 M5 补齐，与出库冲销 {@code #44} 共用 D17 的逆运算还原口径。
 * 冲销不是「把审核反向执行一次」，而是「按逆运算恢复库存 + 留一条 REVERSE 流水」，
 * 详细四步顺序见实现类的 {@code reverseInboundOrder}。
 *
 * <p><b>状态机</b>（D7）：
 * <pre>
 *   0 草稿 ──#34 submit──&gt; 1 待审核 ──#35 audit(pass=true)──&gt; 2 已完成 ──#36 reverse──&gt; 3 已冲销
 *                              └──#35 audit(pass=false)──&gt; 0 草稿（驳回，remark 必填）
 * </pre>
 * 只有 {@code 0 草稿} 可改（#32）/ 可删（#33）；只有 {@code 1 待审核} 可审核（#35）；
 * 只有 {@code 2 已完成} 可冲销（#36）。任何不符合当前状态的操作一律 409（语义冲突，不是权限缺失）。
 *
 * <p>权限：{@code inbound:list}（#29/#30）、{@code inbound:edit}（#31–#33）、
 * {@code inbound:submit}（#34）、{@code inbound:audit}（#35）、{@code inbound:reverse}（#36）。
 * 注解标在实现类方法上（M1/M2 口径）。
 *
 * <p><b>#34 用的是 {@code inbound:submit} 而不是 {@code inbound:edit}</b>：与出库 {@code #42} 对齐。
 * 现阶段 WAREHOUSE 两个码都有、SALES 两个都没有，所以行为不变；但语义上「提交审核」是独立动作，
 * 将来若要放开「只读角色可提交、不可改单」，复用 edit 就会把自己锁死。
 *
 * <p><b>冲销权与审核权分离</b>（D16）：{@code inbound:reverse} 只授 ADMIN，
 * WAREHOUSE 有 {@code inbound:submit} 但没有 {@code inbound:reverse} ——
 * 「能建单的人不能撤销已生效的账」。
 */
public interface InboundOrderService {

    /**
     * {@code #29} 入库单分页列表；{@code items} 恒为 {@code null}（减体积）。
     *
     * @param statusCsv 状态多值，逗号分隔（如 {@code "1,2"}）
     * @param startDate 单据日期起（含），{@code yyyy-MM-dd}
     * @param endDate   单据日期止（含），{@code yyyy-MM-dd}
     */
    PageResult<InboundVO> listInboundOrders(PageQuery pageQuery,
                                            String statusCsv,
                                            String supplierId,
                                            String keyword,
                                            String startDate,
                                            String endDate);

    /** {@code #30} 入库单详情（含 items 明细）。 */
    InboundVO getInboundOrder(Long id);

    /** {@code #31} 新建入库单；落 {@code status=0} 草稿，返回新 id。 */
    Long createInboundOrder(InboundDTO dto);

    /** {@code #32} 修改入库单；仅草稿，非草稿 409。 */
    void updateInboundOrder(Long id, InboundDTO dto);

    /** {@code #33} 删除入库单（逻辑删除）；仅草稿，非草稿 409。 */
    void deleteInboundOrder(Long id);

    /** {@code #34} 提交审核；{@code 0 → 1}，非草稿 409。 */
    void submitInboundOrder(Long id);

    /** {@code #35} 审核 / 驳回；{@code pass=true} 过账（加库存 + 重算加权均价 + 写流水）。 */
    void auditInboundOrder(Long id, AuditDTO dto);

    /**
     * {@code #36} 冲销入库单；{@code 2 已完成 → 3 已冲销}，库存按逆运算回滚。
     *
     * <p>非 {@code status=2} 一律 409（已冲销的单再冲一次也是 409，天然幂等）。
     * 入库冲销受 BR-RV-03 负库存闸门约束：{@code 当前库存 − 冲销数量 < 0} 时直接 409，
     * 库存保持原值、不写 REVERSE 流水、原单仍为「已完成」。
     *
     * @param dto 冲销原因，原样写入 {@code biz_order.audit_remark}（覆盖原审核意见）
     */
    void reverseInboundOrder(Long id, ReverseDTO dto);
}
