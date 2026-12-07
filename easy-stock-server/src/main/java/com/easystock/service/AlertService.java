package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.AlertHandleDTO;
import com.easystock.domain.vo.AlertScanVO;
import com.easystock.domain.vo.AlertVO;

/** 库存预警服务（{@code #54}–{@code #56}），手动扫描与定时任务共用 {@link #scan()}。 */
public interface AlertService {

    PageResult<AlertVO> listAlerts(PageQuery pageQuery, String statusCsv,
                                   String alertTypeCsv, String keyword);

    void handleAlert(Long id, AlertHandleDTO dto);

    /** 扫描核心逻辑；手动接口与定时任务共用，本方法本身不挂权限注解（定时任务没有登录上下文）。 */
    AlertScanVO scan();

    /** HTTP 入口专用包装：只在这里挂 {@code alert:scan} 权限闸门。 */
    AlertScanVO scanByApi();
}
