package com.xuan.service.stats.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.stats.VisitorQueryDTO;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.stats.BlogVisitor;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.stats.VisitorMapper;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.stats.IVisitorService;
import com.xuan.vo.stats.VisitorVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理访客资料，清理访客时保留各站访问历史。
 */
@Service
@RequiredArgsConstructor
public class VisitorServiceImpl implements IVisitorService {

    private final SaTokenAuthorization saTokenAuthorization;
    private final VisitorMapper visitorMapper;
    private final PageViewMapper pageViewMapper;
    private final Clock databaseClock;

    /**
     * 列表和详情共用有效封禁条件，访问次数以现存明细为准。
     *
     * @param visitorQueryDTO 访客、地域、状态和分页参数
     * @return 当前页的访客资料
     */
    @Override
    public Page<VisitorVO> pageVisitors(VisitorQueryDTO visitorQueryDTO) {
        saTokenAuthorization.requireAdminAll("blog:visitor:query");
        Page<VisitorVO> page = new Page<>(visitorQueryDTO.getPage(), visitorQueryDTO.getPageSize());
        return page.setRecords(visitorMapper.selectVisitors(page, visitorQueryDTO, LocalDateTime.now(databaseClock)));
    }

    /**
     * 只删除未封禁或已经到期的访客，有一项不符合就整批回滚。
     *
     * @param visitorIds 要清理的访客 ID 列表
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchDeleteVisitors(List<Long> visitorIds) {
        // 1. 直接按当前封禁状态删除，避免核对后又被封禁的访客遭到清理。
        saTokenAuthorization.requireAdminAll("blog:visitor:delete");
        if (visitorIds.isEmpty()) {
            throw new IllegalArgumentException("请选择访客");
        }
        int deleted = visitorMapper.delete(new LambdaQueryWrapper<BlogVisitor>()
                .in(BlogVisitor::getVisitorId, visitorIds)
                .and(query -> query
                        .eq(BlogVisitor::getIsBlocked, 0)
                        .or()
                        .le(BlogVisitor::getBlockedUntil, LocalDateTime.now(databaseClock))));
        if (deleted != visitorIds.size()) {
            Long remaining = visitorMapper.selectCount(new LambdaQueryWrapper<BlogVisitor>()
                    .in(BlogVisitor::getVisitorId, visitorIds));
            if (deleted + remaining != visitorIds.size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "访客不存在");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先解除访客封禁");
        }

        // 2. 采集先合并访客再写明细。删除成功后再解绑，才能覆盖刚提交的访问。
        pageViewMapper.update(new LambdaUpdateWrapper<BlogPageView>()
                .in(BlogPageView::getVisitorId, visitorIds)
                .set(BlogPageView::getVisitorId, null));
    }
}
