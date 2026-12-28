package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.dto.stats.ArticleRankingQueryDTO;
import com.xuan.dto.stats.RefererRankingQueryDTO;
import com.xuan.dto.stats.StatsQueryDTO;
import com.xuan.result.Result;
import com.xuan.service.stats.IStatisticsService;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.TrendVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

import java.util.List;

/**
 * 管理端全站统计报表。
 */
@Slf4j
@RestController
@RequestMapping("/admin/statistics")
@SaCheckPermission("blog:statistics:query")
@RequiredArgsConstructor
public class AdminStatisticsController {

    private final IStatisticsService statisticsService;

    /**
     * 文章排行只统计博客，不能静默忽略站点参数。
     *
     * @param request 文章排行请求
     */
    @InitBinder("articleRankingQueryDTO")
    void checkArticleFilters(WebRequest request) {
        if (request.getParameter("siteCode") != null) {
            throw new IllegalArgumentException("文章排行不按站点筛选");
        }
    }

    /**
     * 概览、趋势和省份分布始终返回完整结果。
     *
     * @param request 非排行报表请求
     */
    @InitBinder("statsQueryDTO")
    void checkReportFilters(WebRequest request) {
        if (request.getParameter("limit") != null) {
            throw new IllegalArgumentException("仅排行支持限制条数");
        }
    }

    /**
     * 查询访问概览。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 全站内容和所选范围的访问计数
     */
    @GetMapping("/overview")
    public Result<OverviewVO> getOverview(
            @Valid @ModelAttribute StatsQueryDTO statsQueryDTO) {
        log.debug("查询访问概览");
        return Result.ok(statisticsService.getOverview(statsQueryDTO));
    }

    /**
     * 查询访问趋势。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按时间升序补齐的周期列表
     */
    @GetMapping("/trends")
    public Result<List<TrendVO>> listTrends(
            @Valid @ModelAttribute StatsQueryDTO statsQueryDTO) {
        log.debug("查询访问趋势");
        return Result.ok(statisticsService.listTrends(statsQueryDTO));
    }

    /**
     * 查询省份分布。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按访客数降序排列的省份
     */
    @GetMapping("/provinces")
    public Result<List<ProvinceVO>> listProvinces(
            @Valid @ModelAttribute StatsQueryDTO statsQueryDTO) {
        log.debug("查询省份分布");
        return Result.ok(statisticsService.listProvinces(statsQueryDTO));
    }

    /**
     * 查询文章排行。
     *
     * @param articleRankingQueryDTO UTC 日期和排行条数
     * @return 区间内浏览量最高的文章
     */
    @GetMapping("/articles")
    public Result<List<ArticleMetricVO>> rankArticles(
            @Valid @ModelAttribute ArticleRankingQueryDTO articleRankingQueryDTO) {
        log.debug("查询文章排行");
        return Result.ok(statisticsService.rankArticles(articleRankingQueryDTO));
    }

    /**
     * 查询来源排行。
     *
     * @param refererRankingQueryDTO UTC 日期和站点及排行条数
     * @return 各来源浏览量和去重访客数
     */
    @GetMapping("/referers")
    public Result<List<RefererMetricVO>> rankReferers(
            @Valid @ModelAttribute RefererRankingQueryDTO refererRankingQueryDTO) {
        log.debug("查询来源排行");
        return Result.ok(statisticsService.rankReferers(refererRankingQueryDTO));
    }
}
