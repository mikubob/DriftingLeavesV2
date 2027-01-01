package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.ArticleCommentReplyDTO;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.ArticleCommentQueryDTO;
import xyz.xuan.pojo.dto.blog.ArticleCommentDTO;
import xyz.xuan.pojo.entity.ArticleComment;
import xyz.xuan.pojo.vo.ArticleCommentResultVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentListVO;
import xyz.xuan.pojo.vo.admin.ArticleCommentProgressVO;
import xyz.xuan.pojo.vo.blog.ArticleCommentVO;

import java.util.List;

/**
 * 文章评论与回复服务
 */
public interface ArticleCommentService extends IService<ArticleComment> {

    /**
     * 查询可读文章的主评论和回复
     *
     * @param articleId 文章 ID
     * @param pageQuery 分页条件
     * @return 主评论分页结果
     */
    PageResult<ArticleCommentVO> getArticleCommentPage(Long articleId, PageQuery pageQuery);

    /**
     * 发表主评论或回复已通过的评论
     *
     * @param articleId         文章 ID
     * @param articleCommentDTO 评论内容和直接目标
     * @return 新评论 ID 和审核状态
     */
    ArticleCommentResultVO addArticleComment(Long articleId, ArticleCommentDTO articleCommentDTO);

    /**
     * 按管理范围查询文章评论和回复
     *
     * @param articleCommentQueryDTO 分页和筛选条件
     * @return 评论和回复分页结果
     */
    PageResult<ArticleCommentListVO> getAdminCommentPage(ArticleCommentQueryDTO articleCommentQueryDTO);

    /**
     * 查询指定评论的审核上下文
     *
     * @param id 评论 ID
     * @return 评论和上下文
     */
    ArticleCommentDetailVO getArticleCommentDetail(Long id);

    /**
     * 通过后台回复文章评论
     *
     * @param id                     直接回复目标 ID
     * @param articleCommentReplyDTO 回复内容
     * @return 新回复 ID 和审核状态
     */
    ArticleCommentResultVO replyArticleComment(Long id, ArticleCommentReplyDTO articleCommentReplyDTO);

    /**
     * 查询本人文章下自己发出的回复进度
     *
     * @param articleId 本人文章 ID
     * @param pageQuery 分页条件
     * @return 本人回复进度分页结果
     */
    PageResult<ArticleCommentProgressVO> getMyReplyPage(Long articleId, PageQuery pageQuery);

    /**
     * 批量通过待审评论和回复
     *
     * @param ids 评论 ID 列表
     */
    void approveArticleComments(List<Long> ids);

    /**
     * 永久删除选中的评论及其全部下级回复
     *
     * @param ids 评论 ID 列表
     */
    void deleteArticleComments(List<Long> ids);
}
