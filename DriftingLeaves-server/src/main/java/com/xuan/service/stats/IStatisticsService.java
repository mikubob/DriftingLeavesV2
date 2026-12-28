package com.xuan.service.stats;

import com.xuan.dto.stats.ArticleRankingQueryDTO;
import com.xuan.dto.stats.RefererRankingQueryDTO;
import com.xuan.dto.stats.StatsQueryDTO;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.TrendVO;

import java.util.List;

/**
 * 后台访问统计报表服务，所有查询都要求全站范围。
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
}
