package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.ArticleDTO;
import xyz.xuan.pojo.dto.admin.ArticleQueryDTO;
import xyz.xuan.pojo.dto.admin.ArticleReviewDTO;
import xyz.xuan.pojo.dto.admin.ArticleUpdateDTO;
import xyz.xuan.pojo.entity.Article;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.ArticleDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleListVO;
import xyz.xuan.pojo.vo.admin.ArticleOptionsVO;

/**
 * 文章管理、审核与发布服务
 */
public interface ArticleService extends IService<Article> {

    /**
     * 按当前账号的列表权限查询文章或回收站
     *
     * @param articleQueryDTO 分页和筛选条件
     * @return 不含正文的文章分页结果
     */
    PageResult<ArticleListVO> getArticlePage(ArticleQueryDTO articleQueryDTO);

    /**
     * 获取文章编辑选项
     *
     * @return 按显示顺序排列的可见分类和标签
     */
    ArticleOptionsVO getArticleOptions();

    /**
     * 查询后台稿件详情
     *
     * @param articleId 文章 ID
     * @return 包含 Markdown 原文和已有分类、标签的详情
     */
    ArticleDetailVO getArticleDetail(Long articleId);

    /**
     * 新建本人草稿或待审稿
     *
     * @param articleDTO 文章表单
     * @return 新增文章的 ID
     */
    Long addArticle(ArticleDTO articleDTO);

    /**
     * 保存稿件或提交本人稿件审核
     *
     * @param articleId        文章 ID
     * @param articleUpdateDTO 文章编辑表单
     */
    void updateArticle(Long articleId, ArticleUpdateDTO articleUpdateDTO);

    /**
     * 上传文章封面或正文插图
     *
     * @param articleId  已有文章 ID，新稿为空
     * @param uploadEnum 上传用途
     * @param file       单张图片
     * @return 对象键和预览地址
     */
    ImageUploadVO uploadArticleImage(Long articleId, UploadEnum uploadEnum, MultipartFile file);

    /**
     * 通过并发布待审稿，或记录驳回原因
     *
     * @param articleId        文章 ID
     * @param articleReviewDTO 审核结果
     */
    void reviewArticle(Long articleId, ArticleReviewDTO articleReviewDTO);

    /**
     * 直接发布或下架文章
     *
     * @param articleId 文章 ID
     * @param published 1 发布，0 下架
     */
    void updateArticlePublication(Long articleId, Integer published);
}
