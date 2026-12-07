package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.OutboundDTO;
import com.easystock.domain.dto.ReverseDTO;
import com.easystock.domain.vo.OutboundVO;

/**
 * 销售出库单服务（模块 M4 + M5 冲销）—— 对应 {@code /api/outbound-orders} 的 8 个接口（#37–#44）。
 *
 * <p>{@code #44 reverseOutboundOrder} 在 M5 补齐，与入库冲销 {@code #36} 共用 D17 的逆运算还原口径，
 * 但<b>有三处刻意不一致</b>（照抄入库会错）：
 * <ol>
 *   <li>库存方向：{@code Q_B = 当前 + q}（加回），入库冲销是减；</li>
 *   <li><b>没有 BR-RV-03 负库存闸门</b>：加库存不可能加出负数，那条闸门只对入库冲销有意义；</li>
 *   <li><b>不重算 {@code avg_cost}</b>（BR-RV-02）：出库本来就没改过均价，冲销也不该改。</li>
 * </ol>
 *
 * <p><b>状态机</b>（D7，与入库逐字一致）：
 * <pre>
 *   0 草稿 ──#42 submit──&gt; 1 待审核 ──#43 audit(pass=true)──&gt; 2 已完成 ──#44 reverse──&gt; 3 已冲销
 *                              └──#43 audit(pass=false)──&gt; 0 草稿（驳回，remark 必填）
 * </pre>
 * 只有 {@code 0 草稿} 可改（#40）/ 可删（#41）；只有 {@code 1 待审核} 可审核（#43）；
 * 只有 {@code 2 已完成} 可冲销（#44）。
 *
 * <p><b>权限（与入库的差异，别抄错）</b>：
 * <ul>
 *   <li>{@code outbound:list}（#37 / #38）—— ADMIN / SALES / WAREHOUSE；</li>
 *   <li>{@code outbound:edit}（#39 / #40 / #41）—— ADMIN / SALES；</li>
 *   <li>{@code outbound:submit}（#42）—— ADMIN / SALES；
 *       <b>是独立权限码，不是复用 edit</b>（入库那边 submit 走的是 {@code inbound:edit}）；</li>
 *   <li>{@code outbound:audit}（#43）—— ADMIN / <b>WAREHOUSE</b>（入库那边审核是 ADMIN 独有）。
 *       这正是 D30 的制单/审核分离：销售开单、仓管审单。</li>
 *   <li>{@code outbound:reverse}（#44）—— <b>仅 ADMIN</b>：仓管能审不能撤，销售更是既不能审也不能撤。</li>
 * </ul>
 */
public interface OutboundOrderService {

    /**
     * {@code #37} 出库单分页列表；{@code items} 恒为 {@code null}（减体积）。
     *
     * @param statusCsv 状态多值，逗号分隔（如 {@code "1,2"}）
     * @param startDate 单据日期起（含），{@code yyyy-MM-dd}
     * @param endDate   单据日期止（含），{@code yyyy-MM-dd}
     */
    PageResult<OutboundVO> listOutboundOrders(PageQuery pageQuery,
                                              String statusCsv,
                                              String customerId,
                                              String keyword,
                                              String startDate,
                                              String endDate);

    /** {@code #38} 出库单详情（含 items 明细与 unitCost 成本快照）。 */
    OutboundVO getOutboundOrder(Long id);

    /** {@code #39} 新建出库单；落 {@code status=0} 草稿，返回新 id。 */
    Long createOutboundOrder(OutboundDTO dto);

    /** {@code #40} 修改出库单；仅草稿，非草稿 409。 */
    void updateOutboundOrder(Long id, OutboundDTO dto);

    /** {@code #41} 删除出库单（逻辑删除）；仅草稿，非草稿 409。 */
    void deleteOutboundOrder(Long id);

    /** {@code #42} 提交审核；{@code 0 → 1}，非草稿 409。 */
    void submitOutboundOrder(Long id);

    /**
     * {@code #43} 审核 / 驳回；{@code pass=true} 过账
     * （条件扣库存 + 抄均价快照 + 写流水 + 算成本与毛利）。
     */
    void auditOutboundOrder(Long id, AuditDTO dto);

    /**
     * {@code #44} 冲销出库单；{@code 2 已完成 → 3 已冲销}，库存按逆运算加回。
     *
     * <p>非 {@code status=2} 一律 409（已冲销的单再冲一次也是 409，天然幂等）。
     * 出库冲销<b>不重算均价</b>（BR-RV-02），{@code total_amount} 按
     * {@code (当前 + q) × 当前均价} 派生 —— 因此「冲销能逐位回到审核前的库存状态」。
     *
     * @param dto 冲销原因，原样写入 {@code biz_order.audit_remark}（覆盖原审核意见）
     */
    void reverseOutboundOrder(Long id, ReverseDTO dto);
}
