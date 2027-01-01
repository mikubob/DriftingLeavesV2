package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.ArticleQueryDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.vo.admin.ArticleDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleListVO;
import xyz.xuan.pojo.vo.admin.ArticleOptionVO;
import xyz.xuan.pojo.vo.admin.ArticleTagVO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章资料、编辑选项与稿件状态映射
 */
public interface ArticleMapper extends BaseMapper<Article> {

    /**
     * 按作者范围和筛选条件分页查询后台文章
     *
     * @param page            分页参数
     * @param articleQueryDTO 文章筛选条件
     * @return 不含正文的文章分页结果
     */
    Page<ArticleListVO> selectArticlePage(Page<ArticleListVO> page,
                                          @Param("query") ArticleQueryDTO articleQueryDTO);

    /**
     * 读取后台编辑详情和原分类
     *
     * @param articleId 文章 ID
     * @return 稿件详情，不存在时为空
     */
    ArticleDetailVO selectArticleDetail(@Param("articleId") Long articleId);

    /**
     * 按关联顺序读取已有标签
     *
     * @param articleId 文章 ID
     * @return 含隐藏项的标签列表
     */
    List<ArticleTagVO> selectArticleTags(@Param("articleId") Long articleId);

    /**
     * 查询文章可选分类
     *
     * @return 可见分类
     */
    List<ArticleOptionVO> selectCategoryOptions();

    /**
     * 查询文章可选标签
     *
     * @return 可见标签
     */
    List<ArticleOptionVO> selectTagOptions();

    /**
     * 按原作者、回收状态和送审条件更新稿件
     *
     * @param article 稿件资料和目标状态
     * @return 更新行数
     */
    int updateArticleDraft(Article article);

    /**
     * 按审核或直接发布的来源状态发布未回收文章
     *
     * @param articleId 文章 ID
     * @param reviewed  是否审核通过
     * @param now       本次发布时间
     * @return 发布的文章数
     */
    int publishArticle(@Param("articleId") Long articleId, @Param("reviewed") boolean reviewed,
                       @Param("now") LocalDateTime now);
}
