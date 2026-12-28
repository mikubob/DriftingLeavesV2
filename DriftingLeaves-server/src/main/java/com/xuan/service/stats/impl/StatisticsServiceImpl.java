package com.xuan.service.stats.impl;

import com.xuan.dto.stats.ArticleRankingQueryDTO;
import com.xuan.dto.stats.RefererRankingQueryDTO;
import com.xuan.dto.stats.StatsDateQueryDTO;
import com.xuan.dto.stats.StatsQueryDTO;
import com.xuan.mapper.stats.StatisticsMapper;
import com.xuan.model.stats.StatsRange;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.stats.IStatisticsService;
import com.xuan.time.stats.StatisticsCalendar;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.TrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 按 UTC 自然日划分选区，报表直接读取当前明细和访客资料。
 */
@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements IStatisticsService {

    private final StatisticsMapper statisticsMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final StatisticsCalendar statisticsCalendar;

    /**
     * 只筛选访问指标，文章、评论和留言始终按全站统计。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 全站内容和所选范围的访问计数
     */
    @Override
    public OverviewVO getOverview(StatsQueryDTO statsQueryDTO) {
        StatsRange range = resolveRange(statsQueryDTO, statsQueryDTO.getSiteCode());
        return statisticsMapper.selectOverview(range);
    }

    /**
     * 按 UTC 周期统计访问和新增，累计从选区起算。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按时间升序补齐的周期列表
     */
    @Override
    public List<TrendVO> listTrends(StatsQueryDTO statsQueryDTO) {
        // 1. 按包含首尾的天数选周期，月份和年份按自然日历划分。
        StatsRange range = resolveRange(statsQueryDTO, statsQueryDTO.getSiteCode());
        LocalDate first = range.getFirst();
        LocalDate end = range.getLast().plusDays(1);
        String granularity = "year";
        LocalDate start = first.withDayOfYear(1);
        if (ChronoUnit.DAYS.between(first, end) <= 367) {
            granularity = "day";
            start = first;
        } else if (range.getLast().isBefore(first.plusYears(3))) {
            granularity = "month";
            start = first.withDayOfMonth(1);
        }

        // 2. 首尾周期只取选区内的部分，保留完整周期的首日作为标签。
        List<StatsRange> periods = new ArrayList<>();
        List<LocalDate> dates = new ArrayList<>();
        while (start.isBefore(end)) {
            LocalDate next = switch (granularity) {
                case "day" -> start.plusDays(1);
                case "month" -> start.plusMonths(1);
                default -> start.plusYears(1);
            };
            dates.add(start);
            periods.add(statisticsCalendar.range(start.isBefore(first) ? first : start,
                    (next.isAfter(end) ? end : next).minusDays(1), range.getSiteCode()));
            start = next;
        }

        // 3. 空周期也有一行，累计只加本期首次访问的访客。
        List<TrendVO> trends = statisticsMapper.selectTrends(range, periods);
        long cumulative = 0;
        for (int index = 0; index < trends.size(); index++) {
            TrendVO trend = trends.get(index);
            cumulative += trend.getNewVisitorCount();
            trend.setDate(dates.get(index));
            trend.setGranularity(granularity);
            trend.setCumulativeNewVisitorCount(cumulative);
        }
        return trends;
    }

    /**
     * 按区间内到访的访客去重，每位访客只计入最近记录的省份。
     *
     * @param statsQueryDTO UTC 日期和站点筛选条件
     * @return 按访客数降序排列的省份
     */
    @Override
    public List<ProvinceVO> listProvinces(StatsQueryDTO statsQueryDTO) {
        StatsRange range = resolveRange(statsQueryDTO, statsQueryDTO.getSiteCode());
        return statisticsMapper.selectProvinces(range);
    }

    /**
     * 按区间明细排行，不读取文章累计阅读量。
     *
     * @param articleRankingQueryDTO UTC 日期和排行条数
     * @return 区间内浏览量最高的文章
     */
    @Override
    public List<ArticleMetricVO> rankArticles(ArticleRankingQueryDTO articleRankingQueryDTO) {
        StatsRange range = resolveRange(articleRankingQueryDTO, null);
        return statisticsMapper.selectArticles(range, articleRankingQueryDTO.getLimit());
    }

    /**
     * 按来源统计浏览量，同一访客在同一来源只计一次。
     *
     * @param refererRankingQueryDTO UTC 日期和站点及排行条数
     * @return 各来源浏览量和去重访客数
     */
    @Override
    public List<RefererMetricVO> rankReferers(RefererRankingQueryDTO refererRankingQueryDTO) {
        StatsRange range = resolveRange(refererRankingQueryDTO, refererRankingQueryDTO.getSiteCode());
        return statisticsMapper.selectReferers(range, refererRankingQueryDTO.getLimit());
    }

    /**
     * 校验后台入口和统计权限，缺省日期取同一个 UTC 今天。
     *
     * @param statsDateQueryDTO 起止日期
     * @param siteCode 站点编码，文章排行或查全站时为空
     * @return 换算到数据库时区的半开区间
     */
    private StatsRange resolveRange(StatsDateQueryDTO statsDateQueryDTO, String siteCode) {
        // 1. 先核对全站范围，起止日期都缺省时使用同一个 UTC 日期。
        saTokenAuthorization.requireAdminAll("blog:statistics:query");
        LocalDate today = statisticsCalendar.today();
        LocalDate first = statsDateQueryDTO.getBegin() == null ? today : statsDateQueryDTO.getBegin();
        LocalDate last = statsDateQueryDTO.getEnd() == null ? today : statsDateQueryDTO.getEnd();

        // 2. 起止日均计入选区，最长可选十年的最后一天。
        if (last.isBefore(first) || !last.isBefore(first.plusYears(10))) {
            throw new IllegalArgumentException("统计区间不合法");
        }
        return statisticsCalendar.range(first, last, siteCode);
    }
}
