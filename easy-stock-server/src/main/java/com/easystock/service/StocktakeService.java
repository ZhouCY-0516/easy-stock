package com.easystock.service;

import com.easystock.common.PageQuery;
import com.easystock.common.PageResult;
import com.easystock.domain.dto.AuditDTO;
import com.easystock.domain.dto.StocktakeCreateDTO;
import com.easystock.domain.dto.StocktakeSaveDTO;
import com.easystock.domain.vo.StocktakeVO;

/** 盘点单服务（{@code #45}–{@code #51}），实现在 {@code StocktakeServiceImpl}。 */
public interface StocktakeService {

    PageResult<StocktakeVO> listStocktakes(PageQuery pageQuery, String statusCsv,
                                           String keyword, String startDate, String endDate);

    StocktakeVO getStocktake(Long id);

    Long createStocktake(StocktakeCreateDTO dto);

    void saveStocktakeResult(Long id, StocktakeSaveDTO dto);

    void deleteStocktake(Long id);

    void submitStocktake(Long id);

    void auditStocktake(Long id, AuditDTO dto);
}
