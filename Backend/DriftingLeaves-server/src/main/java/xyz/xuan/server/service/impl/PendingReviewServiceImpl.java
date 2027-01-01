package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.GuestbookMessage;
import xyz.xuan.pojo.enums.ArticleStatusEnum;
import xyz.xuan.pojo.enums.ReviewStatusEnum;
import xyz.xuan.pojo.enums.YesNoEnum;
import xyz.xuan.pojo.vo.admin.PendingReviewVO;
import xyz.xuan.server.mapper.ArticleCommentMapper;
import xyz.xuan.server.mapper.ArticleMapper;
import xyz.xuan.server.mapper.FriendLinkMapper;
import xyz.xuan.server.mapper.GuestbookMessageMapper;
import xyz.xuan.server.service.PendingReviewService;

import java.util.List;

/**
 * 按当前后台账号的有效审核权限统计待审记录
 */
@Service
@RequiredArgsConstructor
public class PendingReviewServiceImpl implements PendingReviewService {

    private final ArticleMapper articleMapper;
    private final ArticleCommentMapper articleCommentMapper;
    private final GuestbookMessageMapper guestbookMessageMapper;
    private final FriendLinkMapper friendLinkMapper;

    /**
     * 仅查询已授权项目，私密主留言沿用审核时的可见范围
     *
     * @return 当前账号的待审数
     */
    @Override
    public PendingReviewVO getPendingReviews() {
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        List<String> permissions = admin.getPermissionList();
        PendingReviewVO pending = new PendingReviewVO();

        boolean canReviewArticles = permissions.contains(AuthConstants.ARTICLE_REVIEW);
        if (canReviewArticles) {
            Long articles = articleMapper.selectCount(Wrappers.<Article>lambdaQuery()
                    .isNull(Article::getTrashTime)
                    .eq(Article::getStatus, ArticleStatusEnum.PENDING.getCode()));
            pending.setArticles(articles);
        }

        boolean canReviewComments = permissions.contains(AuthConstants.COMMENT_REVIEW);
        if (canReviewComments) {
            Long comments = articleCommentMapper.selectCount(Wrappers.<ArticleComment>lambdaQuery()
                    .eq(ArticleComment::getStatus, ReviewStatusEnum.PENDING.getCode()));
            pending.setComments(comments);
        }

        boolean canReviewMessages = permissions.contains(AuthConstants.GUESTBOOK_REVIEW);
        if (canReviewMessages) {
            boolean canReadPrivate = permissions.contains(AuthConstants.GUESTBOOK_DETAILS);
            Long userId = admin.getLoginIdAsLong();
            Long messages = guestbookMessageMapper.selectCount(Wrappers.<GuestbookMessage>lambdaQuery()
                    .isNull(GuestbookMessage::getRootId)
                    .eq(GuestbookMessage::getStatus, ReviewStatusEnum.PENDING.getCode())
                    .and(!canReadPrivate, scope -> scope
                            .eq(GuestbookMessage::getIsPrivate, YesNoEnum.NO.getCode())
                            .or()
                            .eq(GuestbookMessage::getUserId, userId)));
            pending.setMessages(messages);
        }

        boolean canReviewLinks = permissions.contains(AuthConstants.FRIEND_LINK_REVIEW);
        if (canReviewLinks) {
            Long links = friendLinkMapper.selectCount(Wrappers.<FriendLink>lambdaQuery()
                    .eq(FriendLink::getStatus, ReviewStatusEnum.PENDING.getCode()));
            pending.setLinks(links);
        }
        return pending;
    }
}
