package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.ArticleDTO;
import xyz.xuan.pojo.dto.admin.ArticlePublicationDTO;
import xyz.xuan.pojo.dto.admin.ArticleQueryDTO;
import xyz.xuan.pojo.dto.admin.ArticleReviewDTO;
import xyz.xuan.pojo.dto.admin.ArticleTrashDTO;
import xyz.xuan.pojo.dto.admin.ArticleTrashDaysDTO;
import xyz.xuan.pojo.dto.admin.ArticleUpdateDTO;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.ArticleDetailVO;
import xyz.xuan.pojo.vo.admin.ArticleListVO;
import xyz.xuan.pojo.vo.admin.ArticleOptionsVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.ArticleService;
import xyz.xuan.server.service.ArticleTrashService;
import xyz.xuan.server.service.SiteSettingService;

/**
 * 后台文章管理接口
 */
@RestController("adminArticleController")
@RequestMapping("/admin/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleService articleService;
    private final ArticleTrashService articleTrashService;
    private final SiteSettingService siteSettingService;

    /**
     * 分页查询文章或回收站
     *
     * @param articleQueryDTO 分页和筛选条件
     * @return 文章分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.ARTICLE_LIST, "blog:article:list:own"})
    public ResponseResult<PageResult<ArticleListVO>> getArticlePage(@Valid ArticleQueryDTO articleQueryDTO) {
        return ResponseResult.ok(articleService.getArticlePage(articleQueryDTO));
    }

    /**
     * 查询编辑页可选的分类和标签
     *
     * @return 可见分类和标签
     */
    @GetMapping("/options")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:article:options")
    public ResponseResult<ArticleOptionsVO> getArticleOptions() {
        return ResponseResult.ok(articleService.getArticleOptions());
    }

    /**
     * 查询文章编辑详情和审核进度
     *
     * @param id 文章 ID
     * @return 文章详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.ARTICLE_DETAILS, "blog:article:details:own"})
    public ResponseResult<ArticleDetailVO> getArticleDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(articleService.getArticleDetail(id));
    }

    /**
     * 新建文章并按需送审
     *
     * @param articleDTO 文章表单
     * @return 新增文章的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.ARTICLE_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "文章")
    public ResponseResult<Long> addArticle(@Valid @RequestBody ArticleDTO articleDTO) {
        Long articleId = articleService.addArticle(articleDTO);
        return ResponseResult.ok(articleId);
    }

    /**
     * 保存已有稿件并按需送审
     *
     * @param id               文章 ID
     * @param articleUpdateDTO 文章编辑表单
     * @return 保存结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.ARTICLE_UPDATE, AuthConstants.ARTICLE_UPDATE_OWN})
    @LogOperation(action = OperationType.UPDATE, targetType = "文章")
    public ResponseResult<Void> updateArticle(@PathVariable @Positive Long id,
                                              @Valid @RequestBody ArticleUpdateDTO articleUpdateDTO) {
        articleService.updateArticle(id, articleUpdateDTO);
        return ResponseResult.ok();
    }

    /**
     * 审核待审稿，通过时立即发布
     *
     * @param id               文章 ID
     * @param articleReviewDTO 审核结果
     * @return 审核结果响应
     */
    @PutMapping("/{id}/review")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.ARTICLE_REVIEW)
    @LogOperation(action = OperationType.REVIEW, targetType = "文章")
    public ResponseResult<Void> reviewArticle(@PathVariable @Positive Long id,
                                              @Valid @RequestBody ArticleReviewDTO articleReviewDTO) {
        articleService.reviewArticle(id, articleReviewDTO);
        return ResponseResult.ok();
    }

    /**
     * 直接发布或下架文章
     *
     * @param id                    文章 ID
     * @param articlePublicationDTO 发布设置
     * @return 操作结果
     */
    @PutMapping("/{id}/publication")
    @LogOperation(action = OperationType.PUBLISH, targetType = "文章")
    public ResponseResult<Void> updateArticlePublication(
            @PathVariable @Positive Long id, @Valid @RequestBody ArticlePublicationDTO articlePublicationDTO) {
        articleService.updateArticlePublication(id, articlePublicationDTO.getPublished());
        return ResponseResult.ok();
    }

    /**
     * 批量移入回收站或恢复为草稿
     *
     * @param articleTrashDTO 文章 ID 和目标回收状态
     * @return 操作结果
     */
    @PutMapping("/trash")
    @LogOperation(action = OperationType.TRASH, targetType = "文章")
    public ResponseResult<Void> updateArticleTrash(@Valid @RequestBody ArticleTrashDTO articleTrashDTO) {
        articleTrashService.updateArticleTrash(articleTrashDTO.getIds(), articleTrashDTO.getInTrash());
        return ResponseResult.ok();
    }

    /**
     * 设置新回收文章的保留天数
     *
     * @param articleTrashDaysDTO 回收站设置
     * @return 设置结果
     */
    @PutMapping("/trash-days")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:article:trash:config")
    @LogOperation(action = OperationType.SET, targetType = "回收站保留天数")
    public ResponseResult<Void> updateArticleTrashDays(@Valid @RequestBody ArticleTrashDaysDTO articleTrashDaysDTO) {
        siteSettingService.updateArticleTrashDays(articleTrashDaysDTO.getArticleTrashDays());
        return ResponseResult.ok();
    }

    /**
     * 永久删除选中的回收站文章
     *
     * @param batchIdDTO 文章 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:article:delete")
    @LogOperation(action = OperationType.PURGE, targetType = "文章")
    public ResponseResult<Void> purgeArticles(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        articleTrashService.purgeArticles(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 上传文章封面
     *
     * @param articleId 已有文章 ID，新稿为空
     * @param file      单张图片
     * @return 对象键和预览地址
     */
    @PostMapping(value = "/images", params = "kind=COVER")
    @AccessLimit(seconds = 60, maxCount = 5, group = "COVER")
    @LogOperation(action = OperationType.UPLOAD, targetType = "文章封面", targetId = "#articleId")
    public ResponseResult<ImageUploadVO> uploadArticleCover(
            @RequestParam(required = false) @Positive Long articleId, @RequestParam("file") MultipartFile file) {
        return ResponseResult.ok(articleService.uploadArticleImage(articleId, UploadEnum.ARTICLE_COVER, file));
    }

    /**
     * 上传文章正文插图
     *
     * @param articleId 已有文章 ID，新稿为空
     * @param file      单张图片
     * @return 对象键和预览地址
     */
    @PostMapping(value = "/images", params = "kind=CONTENT")
    @AccessLimit(seconds = 60, maxCount = 30, group = "CONTENT")
    @LogOperation(action = OperationType.UPLOAD, targetType = "文章正文插图", targetId = "#articleId")
    public ResponseResult<ImageUploadVO> uploadArticleContentImage(
            @RequestParam(required = false) @Positive Long articleId, @RequestParam("file") MultipartFile file) {
        return ResponseResult.ok(articleService.uploadArticleImage(articleId, UploadEnum.ARTICLE_CONTENT, file));
    }
}
