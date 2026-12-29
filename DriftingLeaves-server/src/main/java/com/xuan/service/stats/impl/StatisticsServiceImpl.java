package com.xuan.service.stats.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.ArticleRankingQueryDTO;
import com.xuan.dto.RefererRankingQueryDTO;
import com.xuan.dto.ReviewQueueQueryDTO;
import com.xuan.dto.StatsDateQueryDTO;
import com.xuan.dto.StatsQueryDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.enumeration.DataScope;
import com.xuan.mapper.interaction.CommentMapper;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.stats.StatisticsMapper;
import com.xuan.model.stats.StatsRange;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.stats.IStatisticsService;
import com.xuan.vo.stats.ArticleMetricVO;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.OverviewVO;
import com.xuan.vo.stats.PreviewVO;
import com.xuan.vo.stats.ProvinceVO;
import com.xuan.vo.stats.RefererMetricVO;
import com.xuan.vo.stats.ReviewQueueVO;
import com.xuan.vo.stats.TrendVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 后台报表、工作台和待审队列，按各自权限限定范围。
 */
@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements IStatisticsService {

    private static final String COMMENT_QUERY = "blog:comment:query";
    private static final String COMMENT_REVIEW = "blog:comment:review";
    private static final String MESSAGE_QUERY = "blog:message:query";
    private static final String MESSAGE_REVIEW = "blog:message:review";

    private final PageViewMapper pageViewMapper;
    private final CommentMapper commentMapper;
    private final MessageMapper messageMapper;
    private final StatisticsMapper statisticsMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final Clock databaseClock;

    @Override
    public OverviewVO getOverview(StatsQueryDTO statsQueryDTO) {
        StatsRange range = resolveRange(statsQueryDTO, statsQueryDTO.getSiteCode());
        return statisticsMapper.selectOverview(range);
    }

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
            periods.add(StatsRange.ofUtcDays(start.isBefore(first) ? first : start,
                    (next.isAfter(end) ? end : next).minusDays(1), range.getSiteCode(), databaseClock.getZone()));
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

    @Override
    public List<ProvinceVO> listProvinces(StatsQueryDTO statsQueryDTO) {
        StatsRange range = resolveRange(statsQueryDTO, statsQueryDTO.getSiteCode());
        return statisticsMapper.selectProvinces(range);
    }

    @Override
    public List<ArticleMetricVO> rankArticles(ArticleRankingQueryDTO articleRankingQueryDTO) {
        StatsRange range = resolveRange(articleRankingQueryDTO, null);
        return statisticsMapper.selectArticles(range, articleRankingQueryDTO.getLimit());
    }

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
        LocalDate today = StatsRange.statisticsDate(databaseClock.instant());
        LocalDate first = statsDateQueryDTO.getBegin() == null ? today : statsDateQueryDTO.getBegin();
        LocalDate last = statsDateQueryDTO.getEnd() == null ? today : statsDateQueryDTO.getEnd();

        // 2. 起止日均计入选区，最长可选十年的最后一天。
        if (last.isBefore(first) || !last.isBefore(first.plusYears(10))) {
            throw new IllegalArgumentException("统计区间不合法");
        }
        return StatsRange.ofUtcDays(first, last, siteCode, databaseClock.getZone());
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardVO getDashboard() {
        // 1. 先取当前账号的有效授权。全站 PV 按 UTC 日期换算到数据库时区。
        long userId = StpUtil.getLoginIdAsLong();
        Map<String, DataScope> permissions = saTokenAuthorization.getGrants(userId).getPermissions();
        boolean adminAll = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS) == DataScope.ALL;
        ZonedDateTime now = ZonedDateTime.now(databaseClock);
        LocalDate date = StatsRange.statisticsDate(now.toInstant());
        DashboardVO dashboard = new DashboardVO();
        dashboard.setUserId(userId);
        dashboard.setAsOf(now.toLocalDateTime());
        dashboard.setStatisticsDate(date);
        if (adminAll && permissions.get("blog:statistics:query") == DataScope.ALL) {
            StatsRange today = StatsRange.ofUtcDays(date, date, null, databaseClock.getZone());
            // 只按访问时间计数，匿名和已经解绑的明细也计入全站浏览量。
            dashboard.setPageViewCount(pageViewMapper.selectCount(new LambdaQueryWrapper<BlogPageView>()
                    .ge(BlogPageView::getViewTime, today.getBegin())
                    .lt(BlogPageView::getViewTime, today.getEnd())));
        }

        // 2. 评论按文章作者过滤，窗口和总数用同一分页查询。
        if (permissions.containsKey(COMMENT_QUERY) && permissions.containsKey(COMMENT_REVIEW)) {
            DataScope scope = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, COMMENT_QUERY, COMMENT_REVIEW);
            Page<PreviewVO> comments = new Page<>(1, 20);
            Long authorId = scope == DataScope.SELF ? userId : null;
            List<PreviewVO> records = commentMapper.selectPendingComments(comments, authorId, false);
            dashboard.setCommentReviewScope(scope.name());
            dashboard.setPendingCommentCount(comments.getTotal());
            dashboard.setPendingComments(getPendingItems(records));
        }

        // 3. 留言不提供本人管理范围，任一权限受限都不返回提醒。
        if (adminAll && permissions.get(MESSAGE_QUERY) == DataScope.ALL
                && permissions.get(MESSAGE_REVIEW) == DataScope.ALL) {
            Page<PreviewVO> messages = new Page<>(1, 20);
            List<PreviewVO> records = messageMapper.selectPendingMessages(messages, false);
            dashboard.setMessageReviewScope(DataScope.ALL.name());
            dashboard.setPendingMessageCount(messages.getTotal());
            dashboard.setPendingMessages(getPendingItems(records));
        }
        return dashboard;
    }

    @Override
    @Transactional(readOnly = true)
    public ReviewQueueVO pageReviewQueue(ReviewQueueQueryDTO reviewQueueQueryDTO) {
        // 1. 按队列分别检查读取权限和审核范围。只读用户不缩小原查询范围。
        long userId = StpUtil.getLoginIdAsLong();
        Map<String, DataScope> permissions = saTokenAuthorization.getGrants(userId).getPermissions();
        Page<PreviewVO> page = new Page<>(reviewQueueQueryDTO.getPage(), reviewQueueQueryDTO.getPageSize());
        boolean canReview;
        DataScope scope;
        if ("comment".equals(reviewQueueQueryDTO.getKind())) {
            canReview = permissions.containsKey(COMMENT_REVIEW);
            scope = canReview
                    ? saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, COMMENT_QUERY, COMMENT_REVIEW)
                    : saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, COMMENT_QUERY);
            Long authorId = scope == DataScope.SELF ? userId : null;
            page.setRecords(commentMapper.selectPendingComments(page, authorId, true));
        } else {
            saTokenAuthorization.requireAdminAll(MESSAGE_QUERY);
            canReview = permissions.get(MESSAGE_REVIEW) == DataScope.ALL;
            scope = DataScope.ALL;
            page.setRecords(messageMapper.selectPendingMessages(page, true));
        }

        // 2. 私密原文已在数据库查询中排除，普通摘要按字符限制长度。
        for (PreviewVO record : page.getRecords()) {
            String content = record.getPreview();
            if (content != null && content.codePointCount(0, content.length()) > 180) {
                record.setPreview(content.substring(0, content.offsetByCodePoints(0, 180)));
            }
        }
        return new ReviewQueueVO(scope.name(), canReview, new ReviewQueueVO.Items(
                page.getCurrent(), page.getSize(), page.getTotal(), page.getPages(), page.getRecords()));
    }

    /**
     * 提醒不包含署名和原文。
     *
     * @param records 本次提醒窗口
     * @return 仅含 ID 和时间的提醒
     */
    private List<DashboardVO.PendingItem> getPendingItems(List<PreviewVO> records) {
        return records.stream()
                .map(record -> new DashboardVO.PendingItem(record.getId(), record.getCreateTime()))
                .toList();
    }
}
