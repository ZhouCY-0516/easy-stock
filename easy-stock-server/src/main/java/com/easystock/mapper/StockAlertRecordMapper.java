package com.easystock.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.easystock.domain.entity.StockAlertRecord;
import com.easystock.domain.vo.AlertVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** 库存预警记录数据访问。台账型数据：只 INSERT 与「未处理 → 已处理」，不物理删除。 */
public interface StockAlertRecordMapper extends BaseMapper<StockAlertRecord> {

    /**
     * {@code #55} 处理预警：{@code status = 0 → 1}，带状态条件的 UPDATE 同时充当幂等闸门。
     *
     * @return 影响行数；0 表示已被别人处理过，调用方抛 409
     */
    @Update("UPDATE stock_alert_record " +
            "   SET status = 1, handle_remark = #{handleRemark}, " +
            "       handle_by = #{handleBy}, handle_time = NOW() " +
            " WHERE id = #{id} AND status = 0")
    int handle(@Param("id") Long id,
               @Param("handleRemark") String handleRemark,
               @Param("handleBy") Long handleBy);

    /** {@code #54} 预警分页列表（联 sys_user 取处理人姓名，写在本包 XML）。 */
    IPage<AlertVO> selectAlertPage(IPage<AlertVO> page,
                                   @Param("statuses") List<Integer> statuses,
                                   @Param("alertTypes") List<String> alertTypes,
                                   @Param("keyword") String keyword);
}
