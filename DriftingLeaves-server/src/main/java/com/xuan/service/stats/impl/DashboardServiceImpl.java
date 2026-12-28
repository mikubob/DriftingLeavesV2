package com.xuan.service.stats.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.stats.ReviewQueueQueryDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.mapper.interaction.CommentMapper;
import com.xuan.mapper.interaction.MessageMapper;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.model.stats.StatsRange;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.service.stats.IDashboardService;
import com.xuan.time.stats.StatisticsCalendar;
import com.xuan.vo.stats.DashboardVO;
import com.xuan.vo.stats.PreviewVO;
import com.xuan.vo.stats.ReviewQueueVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

/**
 * 按请求授权裁剪工作台数据，不缓存账号的提醒或私密内容。
 */
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements IDashboardService {

    private static final String COMMENT_QUERY = "blog:comment:query";
    private static final String COMMENT_REVIEW = "blog:comment:review";
    private static final String MESSAGE_QUERY = "blog:message:query";
    private static final String MESSAGE_REVIEW = "blog:message:review";

    private final SaTokenAuthorization saTokenAuthorization;
    private final SaTokenGrantCache saTokenGrantCache;
    private final PageViewMapper pageViewMapper;
    private final CommentMapper commentMapper;
    private final MessageMapper messageMapper;
    private final Clock databaseClock;
    private final StatisticsCalendar statisticsCalendar;

    /**
     * 同一时刻确定统计日和快照时间，提醒只发给同时拥有查询和审核权限的账号。
     *
     * @return 无权读取的数字和窗口为空，有权但无记录时为零和空数组
     */
    @Override
    @Transactional(readOnly = true)
    public DashboardVO getDashboard() {
        // 1. 先取当前账号的有效授权。全站 PV 按 UTC 日期换算到数据库时区。
        long userId = StpUtil.getLoginIdAsLong();
        Map<String, DataScope> permissions = saTokenGrantCache.get(userId).getPermissions();
        boolean adminAll = saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS) == DataScope.ALL;
        ZonedDateTime now = ZonedDateTime.now(databaseClock);
        LocalDate date = statisticsCalendar.statisticsDate(now.toInstant());
        DashboardVO dashboard = new DashboardVO();
        dashboard.setUserId(userId);
        dashboard.setAsOf(now.toLocalDateTime());
        dashboard.setStatisticsDate(date);
        if (adminAll && permissions.get("blog:statistics:query") == DataScope.ALL) {
            StatsRange today = statisticsCalendar.range(date, date, null);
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

    /**
     * 查询待审项。没有审核权时仍可按查询权限只读浏览。
     *
     * @param reviewQueueQueryDTO 队列类型和分页参数
     * @return 队列范围、是否可审核和当前页
     */
    @Override
    @Transactional(readOnly = true)
    public ReviewQueueVO pageReviewQueue(ReviewQueueQueryDTO reviewQueueQueryDTO) {
        // 1. 按队列分别检查读取权限和审核范围。只读用户不缩小原查询范围。
        long userId = StpUtil.getLoginIdAsLong();
        Map<String, DataScope> permissions = saTokenGrantCache.get(userId).getPermissions();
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
