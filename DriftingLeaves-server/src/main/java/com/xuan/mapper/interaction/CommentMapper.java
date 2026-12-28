package com.xuan.mapper.interaction;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.discussion.AdminCommentQueryDTO;
import com.xuan.entity.interaction.BlogComment;
import com.xuan.vo.discussion.CommentReviewVO;
import com.xuan.vo.stats.PreviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 评论及回复 Mapper。
 */
@Mapper
public interface CommentMapper extends BaseMapper<BlogComment> {

    /**
     * 联查评论署名、直接回复对象及子回复标记。
     *
     * @param page 列表分页，对话按 ID 读取时为空
     * @param commentQueryDTO 列表筛选条件，按 ID 读取时为空
     * @param commentIds 对话根和当前页 ID，列表查询时为空
     * @param authorId 限制文章作者，全部范围为空
     * @return 当前范围内的评论详情
     */
    List<CommentReviewVO> selectCommentReviews(
            Page<CommentReviewVO> page,
            @Param("commentQueryDTO") AdminCommentQueryDTO commentQueryDTO,
            @Param("commentIds") List<Long> commentIds,
            @Param("authorId") Long authorId);

    /**
     * 按文章归属核对整批目标，不读取正文。
     *
     * @param commentIds 所选评论 ID
     * @param authorId 限制文章作者，全部范围为空
     * @return 允许操作的评论及原状态
     */
    List<BlogComment> selectScopedComments(@Param("commentIds") List<Long> commentIds,
                                           @Param("authorId") Long authorId);

    /**
     * 分页读取待审评论，提醒模式只读取 ID 和时间。
     *
     * @param page 队列或提醒窗口
     * @param authorId 限制文章作者，全部范围为空
     * @param preview 是否查询署名和摘要
     * @return 最新的待审评论在前
     */
    List<PreviewVO> selectPendingComments(Page<PreviewVO> page,
                                          @Param("authorId") Long authorId,
                                          @Param("preview") boolean preview);
}
