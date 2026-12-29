package com.xuan.service.stats;

import com.xuan.dto.ArticleRankingQueryDTO;
import com.xuan.dto.RefererRankingQueryDTO;
import com.xuan.dto.ReviewQueueQueryDTO;
import com.xuan.dto.StatsQueryDTO;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.ReviewQueueVO;
import com.xuan.vo.stats.TrendVO;

import java.util.List;

/**
 * 后台报表、工作台和待审队列，按各自权限限定范围。
 */
public interface IStatisticsService {

    /**
     * 有全站统计权限时查询访问概览。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 全站内容和所选范围的访问计数
     */
    OverviewVO getOverview(StatsQueryDTO statsQueryDTO);

    /**
     * 有全站统计权限时查询访问趋势。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按时间升序补齐的周期列表
     */
    List<TrendVO> listTrends(StatsQueryDTO statsQueryDTO);

    /**
     * 有全站统计权限时查询省份分布。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按访客数降序排列的省份
     */
    List<ProvinceVO> listProvinces(StatsQueryDTO statsQueryDTO);

    /**
     * 有全站统计权限时查询文章排行。
     *
     * @param articleRankingQueryDTO UTC 日期和排行条数
     * @return 区间内浏览量最高的文章
     */
    List<ArticleMetricVO> rankArticles(ArticleRankingQueryDTO articleRankingQueryDTO);

    /**
     * 有全站统计权限时查询来源排行。
     *
     * @param refererRankingQueryDTO UTC 日期和站点及排行条数
     * @return 各来源浏览量和去重访客数
     */
    List<RefererMetricVO> rankReferers(RefererRankingQueryDTO refererRankingQueryDTO);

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
