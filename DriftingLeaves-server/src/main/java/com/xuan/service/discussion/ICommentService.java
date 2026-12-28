package com.xuan.service.discussion;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.discussion.AdminCommentQueryDTO;
import com.xuan.dto.discussion.ConversationQueryDTO;
import com.xuan.vo.discussion.CommentReviewVO;
import com.xuan.vo.discussion.ConversationVO;

import java.util.List;

/**
 * 按文章作者限定范围的评论审核服务。
 */
public interface ICommentService {

    /**
     * 按文章作者范围分页查询评论，回收站文章的评论仍可管理。
     *
     * @param commentQueryDTO 评论筛选条件和分页参数
     * @return 最新的评论在前，未匹配时返回空页
     */
    Page<CommentReviewVO> pageComments(AdminCommentQueryDTO commentQueryDTO);

    /**
     * 在查询范围内定位评论对话，目标不存在或超出范围时返回 404。
     *
     * @param commentId 目标评论 ID
     * @param conversationQueryDTO 回复分页参数，省略页码时定位目标
     * @return 根评论和一页回复
     */
    ConversationVO<CommentReviewVO> getCommentConversation(Long commentId, ConversationQueryDTO conversationQueryDTO);

    /**
     * 批量审核当前账号有权管理的评论。移动端还需查询权，所选评论必须同时属于两个权限允许的范围。
     * 通过回复不会自动通过祖先，任一目标缺失或状态冲突时整批回滚。
     *
     * @param commentIds 非空且互不重复的评论 ID 列表
     * @param status 审核结果，1 通过、2 驳回
     */
    void batchReviewComments(List<Long> commentIds, Integer status);

    /**
     * 在删除权限范围内删除评论及其全部回复，父子同时选中时只删除一次。
     *
     * @param commentIds 非空且互不重复的评论 ID 列表
     */
    void batchDeleteComments(List<Long> commentIds);
}
