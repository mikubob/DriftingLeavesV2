package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.GuestbookMessageReader;
import xyz.xuan.pojo.dto.GuestbookMessageReplyDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.GuestbookMessageQueryDTO;
import xyz.xuan.pojo.dto.blog.GuestbookMessageDTO;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.ReviewStatusEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.GuestbookMessageResultVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageDetailVO;
import xyz.xuan.pojo.vo.admin.GuestbookMessageListVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageContentVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageReplyVO;
import xyz.xuan.pojo.vo.blog.GuestbookMessageVO;
import xyz.xuan.server.mapper.GuestbookMessageMapper;
import xyz.xuan.server.service.EmailService;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.GuestbookMessageService;
import xyz.xuan.server.service.PermissionService;
import xyz.xuan.server.service.SiteSettingService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 按主留言的可见范围处理留言、审核和回复通知
 */
@Service
@RequiredArgsConstructor
public class GuestbookMessageServiceImpl extends ServiceImpl<GuestbookMessageMapper, GuestbookMessage>
        implements GuestbookMessageService {

    private final GuestbookMessageMapper guestbookMessageMapper;
    private final PermissionService permissionService;
    private final SiteSettingService siteSettingService;
    private final FileRecordService fileRecordService;
    private final EmailService emailService;

    /**
     * 按主留言分页，批量装配本页回复和发言人头像
     *
     * @param pageQuery 分页条件
     * @return 主留言分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public PageResult<GuestbookMessageVO> getGuestbookMessagePage(PageQuery pageQuery) {
        Long userId = Convert.toLong(StpUtil.getLoginIdDefaultNull());
        boolean canReadPrivate = permissionService.canReadPrivateGuestbookMessages(userId);
        GuestbookMessageReader reader = new GuestbookMessageReader(userId, canReadPrivate);
        Page<GuestbookMessageVO> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<GuestbookMessageVO> messages = guestbookMessageMapper.selectRootPage(page, reader);
        List<GuestbookMessageVO> roots = messages.getRecords();
        if (roots.isEmpty()) {
            return PageResult.from(messages);
        }

        List<Long> rootIds = roots.stream().map(GuestbookMessageVO::getId).toList();
        List<GuestbookMessageReplyVO> replies = guestbookMessageMapper.selectReplies(rootIds, reader);
        Map<Long, List<GuestbookMessageReplyVO>> repliesByRoot = replies.stream()
                .collect(Collectors.groupingBy(GuestbookMessageReplyVO::getRootId));
        for (GuestbookMessageVO root : roots) {
            root.setReplies(repliesByRoot.getOrDefault(root.getId(), List.of()));
        }

        List<GuestbookMessageContentVO> entries = Stream.<GuestbookMessageContentVO>concat(roots.stream(),
                        replies.stream())
                .toList();
        List<String> avatarKeys = entries.stream()
                .map(GuestbookMessageContentVO::getAvatar)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, String> avatarUrls = fileRecordService.getImageUrls(avatarKeys);
        for (GuestbookMessageContentVO entry : entries) {
            if (entry.getAvatar() != null) {
                entry.setAvatar(avatarUrls.get(entry.getAvatar()));
            }
        }
        return PageResult.from(messages);
    }

    /**
     * 使用博客登录身份发表主留言，仅按当前审核开关决定初始状态
     *
     * @param guestbookMessageDTO 留言正文和私密设置
     * @return 主留言 ID 和审核状态
     */
    @Override
    public GuestbookMessageResultVO addGuestbookMessage(GuestbookMessageDTO guestbookMessageDTO) {
        Long userId = StpUtil.getLoginIdAsLong();
        SiteSetting site = getOpenGuestbook();
        GuestbookMessage message = BeanUtil.copyProperties(guestbookMessageDTO, GuestbookMessage.class);
        message.setUserId(userId);
        message.setStatus(ReviewStatusEnum.PENDING.getCode());
        if (site.getGuestbookReview() == 0) {
            message.setStatus(ReviewStatusEnum.APPROVED.getCode());
        }
        int inserted = guestbookMessageMapper.insert(message);
        if (inserted != 1) {
            throw new BusinessException(500, "留言保存失败");
        }
        return new GuestbookMessageResultVO(message.getId(), message.getStatus());
    }

    /**
     * 留言关闭时禁止新增主留言和管理员回复
     *
     * @return 当前站点设置
     */
    private SiteSetting getOpenGuestbook() {
        SiteSetting site = siteSettingService.getCurrentSiteSetting();
        if (site.getGuestbookEnabled() != 1) {
            throw new BusinessException(403, "留言已关闭");
        }
        return site;
    }

    /**
     * 后台入口已鉴权，查看他人的私密讨论另需详情权限
     *
     * @return 当前后台用户及查看范围
     */
    private GuestbookMessageReader getAdminReader() {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        Long userId = admin.getLoginIdAsLong();
        boolean canReadPrivate = admin.hasPermission(AuthConstants.GUESTBOOK_DETAILS);
        return new GuestbookMessageReader(userId, canReadPrivate);
    }

    /**
     * 按主留言可见范围分页查询主留言和回复
     *
     * @param guestbookMessageQueryDTO 分页和筛选条件
     * @return 当前管理员可见的记录
     */
    @Override
    public PageResult<GuestbookMessageListVO> getAdminMessagePage(GuestbookMessageQueryDTO guestbookMessageQueryDTO) {
        GuestbookMessageReader reader = getAdminReader();
        Page<GuestbookMessageListVO> page = new Page<>(guestbookMessageQueryDTO.getPageNum(),
                guestbookMessageQueryDTO.getPageSize());
        Page<GuestbookMessageListVO> messages = guestbookMessageMapper.selectMessagePage(page,
                guestbookMessageQueryDTO, reader);
        return PageResult.from(messages);
    }

    /**
     * 读取详情和所属讨论的正文，主留言缺失时不返回回复
     *
     * @param id 留言或回复 ID
     * @return 留言和上下文
     */
    @Override
    public GuestbookMessageDetailVO getGuestbookMessageDetail(Long id) {
        GuestbookMessageDetailVO detail = guestbookMessageMapper.selectMessageDetail(id);
        if (detail == null) {
            throw new BusinessException(404, "留言不存在或不可见");
        }
        return detail;
    }

    /**
     * 仅通过待审主留言，命中数与去重后的 ID 数不符时整批回滚
     *
     * @param ids 主留言 ID 列表
     */
    @Override
    @Transactional
    public void approveGuestbookMessages(List<Long> ids) {
        GuestbookMessageReader reader = getAdminReader();
        List<Long> uniqueIds = ids.stream().distinct().toList();
        int updated = guestbookMessageMapper.update(Wrappers.<GuestbookMessage>lambdaUpdate()
                .in(GuestbookMessage::getId, uniqueIds)
                .isNull(GuestbookMessage::getRootId)
                .eq(GuestbookMessage::getStatus, ReviewStatusEnum.PENDING.getCode())
                .and(!reader.isPrivateAccess(), scope -> scope
                        .eq(GuestbookMessage::getIsPrivate, YesNoEnum.NO.getCode())
                        .or()
                        .eq(GuestbookMessage::getUserId, reader.getUserId()))
                .set(GuestbookMessage::getStatus, ReviewStatusEnum.APPROVED.getCode()));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(409, "存在已处理或不可审核的留言");
        }
    }

    /**
     * 向可见且已通过的目标写入一条免审回复，提交后才通知直接被回复人
     *
     * @param id                       直接回复目标 ID
     * @param guestbookMessageReplyDTO 回复正文
     * @return 新回复 ID
     */
    @Override
    @Transactional
    public Long replyGuestbookMessage(Long id, GuestbookMessageReplyDTO guestbookMessageReplyDTO) {
        getOpenGuestbook();
        GuestbookMessageReader reader = getAdminReader();
        GuestbookMessage reply = GuestbookMessage.builder()
                .replyId(id)
                .content(guestbookMessageReplyDTO.getContent())
                .build();
        int inserted = guestbookMessageMapper.insertReply(reply, reader);
        if (inserted != 1) {
            boolean blockedByPrivacy = isReplyBlockedByPrivacy(id, reader);
            if (blockedByPrivacy) {
                throw new BusinessException(403, "无权回复他人的私密留言");
            }
            throw new BusinessException(404, "回复目标不存在或未通过");
        }

        Long replyId = reply.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /**
             * 提交成功后按回复 ID 异步复核投递条件
             */
            @Override
            public void afterCommit() {
                emailService.sendGuestbookReply(replyId);
            }
        });
        return replyId;
    }

    /**
     * 条件插入未命中时，仅为无私密查看权限的管理员区分越权和目标失效
     *
     * @param id     直接回复目标 ID
     * @param reader 管理员查看范围
     * @return 是否因无权查看他人的私密讨论而无法回复
     */
    private boolean isReplyBlockedByPrivacy(Long id, GuestbookMessageReader reader) {
        if (reader.isPrivateAccess()) {
            return false;
        }
        GuestbookMessage root = getApprovedMessageScope(id);
        if (root != null && root.getRootId() != null) {
            root = getApprovedMessageScope(root.getRootId());
        }
        if (root == null || root.getRootId() != null) {
            return false;
        }
        return root.getIsPrivate() == YesNoEnum.YES.getCode() && !reader.getUserId().equals(root.getUserId());
    }

    /**
     * 只查询已通过记录的归属和私密标记，不读取正文
     *
     * @param id 留言或回复 ID
     * @return 目标不存在或未通过时为空
     */
    private GuestbookMessage getApprovedMessageScope(Long id) {
        return guestbookMessageMapper.selectOne(Wrappers.<GuestbookMessage>lambdaQuery()
                .select(GuestbookMessage::getRootId, GuestbookMessage::getUserId, GuestbookMessage::getIsPrivate)
                .eq(GuestbookMessage::getId, id)
                .eq(GuestbookMessage::getStatus, ReviewStatusEnum.APPROVED.getCode()));
    }

    /**
     * 跳过不存在的记录，确认其余记录均可见后合并删除
     *
     * @param ids 留言或回复 ID 列表
     */
    @Override
    @Transactional
    public void deleteGuestbookMessages(List<Long> ids) {
        GuestbookMessageReader reader = getAdminReader();
        List<Long> branchIds = guestbookMessageMapper.selectBranchIds(ids, reader);
        List<Long> excludedIds = ids.stream().filter(id -> !branchIds.contains(id)).toList();
        if (!excludedIds.isEmpty()) {
            boolean hasHiddenMessages = guestbookMessageMapper.exists(Wrappers.<GuestbookMessage>lambdaQuery()
                    .in(GuestbookMessage::getId, excludedIds));
            if (hasHiddenMessages) {
                throw new BusinessException(403, "无权删除该讨论");
            }
        }
        if (!branchIds.isEmpty()) {
            guestbookMessageMapper.deleteByIds(branchIds);
        }
    }
}
