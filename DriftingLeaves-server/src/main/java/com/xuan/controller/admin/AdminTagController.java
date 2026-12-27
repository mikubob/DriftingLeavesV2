package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.article.TagDTO;
import com.xuan.dto.article.TagPageQueryDTO;
import com.xuan.entity.article.BlogTag;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.article.ITagService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端标签接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/tags")
@RequiredArgsConstructor
public class AdminTagController {

    private final ITagService tagService;

    /**
     * 分页查询后台标签
     *
     * @param queryDTO 标签分页查询参数
     * @return 标签分页结果
     */
    @GetMapping
    @SaCheckPermission("blog:tag:query")
    public Result<Page<BlogTag>> pageTags(@Valid @ModelAttribute TagPageQueryDTO queryDTO) {
        log.debug("分页查询后台标签，页码={}，每页条数={}", queryDTO.getPage(), queryDTO.getPageSize());
        return Result.ok(tagService.pageTags(queryDTO));
    }

    /**
     * 查询标签详情
     *
     * @param tagId 标签 ID
     * @return 标签详情
     */
    @GetMapping("/detail/{tagId}")
    @SaCheckPermission("blog:tag:query")
    public Result<BlogTag> getTagById(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String tagId) {
        log.debug("查询标签详情，标签 ID={}", tagId);
        return Result.ok(tagService.getTagById(Long.valueOf(tagId)));
    }

    /**
     * 新增标签
     *
     * @param tagDTO 新增标签参数
     * @return 新增的标签
     */
    @PostMapping("/add")
    @SaCheckPermission("blog:tag:create")
    @OperationLog(value = OperationType.CREATE, target = "blog:tag", targetId = "#result.data.tagId",
            fields = {"tagName", "slug"})
    public Result<BlogTag> addTag(@Valid @RequestBody TagDTO tagDTO) {
        BlogTag tag = tagService.addTag(tagDTO);
        log.info("新增标签成功，标签 ID={}", tag.getTagId());
        return Result.ok(tag);
    }

    /**
     * 修改标签
     *
     * @param tagId 标签 ID
     * @param tagDTO 标签资料
     * @return 修改后的标签
     */
    @PutMapping("/update/{tagId}")
    @SaCheckPermission("blog:tag:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:tag", targetId = "#tagId",
            fields = {"tagName", "slug"})
    public Result<BlogTag> updateTag(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String tagId,
            @Valid @RequestBody TagDTO tagDTO) {
        BlogTag tag = tagService.updateTag(Long.valueOf(tagId), tagDTO);
        log.info("修改标签成功，标签 ID={}", tagId);
        return Result.ok(tag);
    }

    /**
     * 批量删除标签
     *
     * @param batchIdsDTO 标签 ID 列表
     * @return 操作结果
     */
    @PostMapping("/BatchDelete")
    @SaCheckPermission("blog:tag:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:tag", targetId = "#batchIdsDTO.ids")
    public Result<Void> batchDeleteTags(@Valid @RequestBody BatchIdsDTO batchIdsDTO) {
        tagService.batchDeleteTags(batchIdsDTO.getIds());
        log.info("批量删除标签成功，数量={}", batchIdsDTO.getIds().size());
        return Result.ok(null);
    }
}
