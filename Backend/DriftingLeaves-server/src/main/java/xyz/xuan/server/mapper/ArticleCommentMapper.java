package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.ArticleCommentNotification;
import xyz.xuan.pojo.dto.admin.ArticleCommentQueryDTO;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.vo.admin.ArticleCommentDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentListVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentReplyVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentVO;

import java.util.List;

/**
 * 文章评论、讨论上下文和回复通知查询
 */
public interface ArticleCommentMapper extends BaseMapper<ArticleComment> {

    /**
     * 分页查询已通过的主评论
     *
     * @param page      分页参数
     * @param articleId 文章 ID
     * @return 主评论分页结果
     */
    Page<ArticleCommentVO> selectRootPage(Page<ArticleCommentVO> page, @Param("articleId") Long articleId);

    /**
     * 批量查询本页讨论中的已通过回复
     *
     * @param articleId 文章 ID
     * @param rootIds   主评论 ID 列表
     * @return 按发表顺序排列的回复
     */
    List<ArticleCommentReplyVO> selectReplies(@Param("articleId") Long articleId, @Param("rootIds") List<Long> rootIds);

    /**
     * 查询可回复的目标及其所属讨论
     *
     * @param id 目标评论 ID
     * @return 目标不可见时为空
     */
    ArticleComment selectVisibleComment(@Param("id") Long id);

    /**
     * 按文章归属和筛选条件查询后台评论
     *
     * @param page     分页参数
     * @param query    搜索条件
     * @param authorId 限定文章作者 ID，有全站权限时为空
     * @return 评论与回复分页结果
     */
    Page<ArticleCommentListVO> selectCommentPage(Page<ArticleCommentListVO> page,
                                                  @Param("query") ArticleCommentQueryDTO query,
                                                  @Param("authorId") Long authorId);

    /**
     * 查询评论及主评论、直接回复目标的正文
     *
     * @param id 评论 ID
     * @return 审核上下文
     */
    ArticleCommentDetailVO selectCommentDetail(@Param("id") Long id);

    /**
     * 按直接回复关系查找所选评论及全部下级
     *
     * @param ids 选中的评论 ID
     * @return 去重后的分支 ID 列表
     */
    List<Long> selectBranchIds(@Param("ids") List<Long> ids);

    /**
     * 查询已通过且讨论仍可见的非本人回复
     *
     * @param id 回复 ID
     * @return 邮件资料，不满足条件时为空
     */
    ArticleCommentNotification selectReplyNotification(@Param("id") Long id);
}
