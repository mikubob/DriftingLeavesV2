package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.article.AdminArticleQueryDTO;
import com.xuan.dto.article.ArticleFormDTO;
import com.xuan.dto.article.PublishStatusDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.article.IArticleService;
import com.xuan.vo.article.ArticleDetailVO;
import com.xuan.vo.article.ArticleRowVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端文章接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/articles")
@RequiredArgsConstructor
public class AdminArticleController {

    private final IArticleService articleService;

    /**
     * 分页查询后台文章
     *
     * @param adminArticleQueryDTO 文章筛选条件和分页参数
     * @return 按置顶、更新时间和 ID 倒序排列的当前页
     */
    @GetMapping
    @SaCheckPermission("blog:article:query")
    public Result<Page<ArticleRowVO>> pageArticles(@Valid @ModelAttribute AdminArticleQueryDTO adminArticleQueryDTO) {
        log.debug("分页查询后台文章，页码={}，每页条数={}", adminArticleQueryDTO.getPage(), adminArticleQueryDTO.getPageSize());
        return Result.ok(articleService.pageArticles(adminArticleQueryDTO));
    }

    /**
     * 查询文章详情
     *
     * @param articleId 文章 ID
     * @return 文章原文和关联
     */
    @GetMapping("/{articleId}")
    @SaCheckPermission("blog:article:query")
    public Result<ArticleDetailVO> getArticleById(
            @PathVariable Long articleId) {
        log.debug("查询文章详情，文章 ID={}", articleId);
        return Result.ok(articleService.getArticleById(articleId));
    }

    /**
     * 新增文章
     *
     * @param articleFormDTO 文章表单
     * @return 含新 ID 的文章
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("blog:article:create")
    @OperationLog(value = OperationType.CREATE, target = "blog:article", targetId = "#result.data.articleId",
            fieldsKey = "form", fields = {"status", "visibility"})
    public Result<ArticleDetailVO> addArticle(@Valid @RequestBody ArticleFormDTO articleFormDTO) {
        ArticleDetailVO article = articleService.addArticle(articleFormDTO);
        log.info("新增文章成功，文章 ID={}", article.getArticleId());
        return Result.ok(article);
    }

    /**
     * 修改文章
     *
     * @param articleId 文章 ID
     * @param articleFormDTO 文章表单
     * @return 修改后的文章
     */
    @PutMapping("/{articleId}")
    @SaCheckPermission("blog:article:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:article", targetId = "#articleId",
            fieldsKey = "form", fields = {"status", "visibility"})
    public Result<ArticleDetailVO> updateArticle(
            @PathVariable Long articleId,
            @Valid @RequestBody ArticleFormDTO articleFormDTO) {
        ArticleDetailVO article = articleService.updateArticle(articleId, articleFormDTO);
        log.info("修改文章成功，文章 ID={}", articleId);
        return Result.ok(article);
    }

    /**
     * 批量修改文章状态
     *
     * @param articleStatusDTO 文章 ID 列表和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("blog:article:publish")
    @OperationLog(value = OperationType.STATUS, target = "blog:article", targetId = "#articleStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateArticleStatus(@Valid @RequestBody PublishStatusDTO articleStatusDTO) {
        articleService.batchUpdateArticleStatus(articleStatusDTO.getIds(), articleStatusDTO.getStatus());
        log.info("批量修改文章状态成功，数量={}，状态={}", articleStatusDTO.getIds().size(), articleStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 批量回收文章
     *
     * @param articleIds 所选文章 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("blog:article:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:article", targetId = "#articleIds")
    public Result<Void> batchRecycleArticles(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> articleIds) {
        articleService.batchRecycleArticles(articleIds);
        log.info("回收文章成功，数量={}", articleIds.size());
        return Result.ok(null);
    }

    /**
     * 批量恢复文章为下架状态
     *
     * @param batchIdsDTO 回收站文章 ID 列表
     * @return 操作结果
     */
    @PutMapping("/restore")
    @SaCheckPermission("blog:article:restore")
    @OperationLog(value = OperationType.STATUS, target = "blog:article", targetId = "#batchIdsDTO.ids")
    public Result<Void> batchRestoreArticles(@Valid @RequestBody BatchIdsDTO batchIdsDTO) {
        articleService.batchRestoreArticles(batchIdsDTO.getIds());
        log.info("恢复文章成功，数量={}", batchIdsDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量永久删除文章
     *
     * @param articleIds 所选文章 ID 列表
     * @return 操作结果
     */
    @DeleteMapping("/trash")
    @SaCheckPermission({"blog:article:purge", "blog:article:delete"})
    @OperationLog(value = OperationType.DELETE, target = "blog:article", targetId = "#articleIds")
    public Result<Void> batchPurgeArticles(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> articleIds) {
        articleService.batchPurgeArticles(articleIds);
        log.info("永久删除文章成功，数量={}", articleIds.size());
        return Result.ok(null);
    }
}
