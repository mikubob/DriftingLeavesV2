package com.xuan.service.stats;

import com.xuan.dto.stats.ReviewQueueQueryDTO;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.ReviewQueueVO;

/**
 * 工作台摘要与待审预览服务。
 */
public interface IDashboardService {

    /**
     * 查询 UTC 当日全站浏览量及不限日期的审核提醒。
     *
     * @return 无权限的指标和窗口为 null
     */
    DashboardVO getDashboard();

    /**
     * 按查询范围读取队列，有审核权时再与审核范围取交集。
     *
     * @param reviewQueueQueryDTO 队列类型和分页参数
     * @return 当前队列的有效范围和预览
     */
    ReviewQueueVO pageReviewQueue(ReviewQueueQueryDTO reviewQueueQueryDTO);
}
