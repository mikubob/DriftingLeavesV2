package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.entity.article.BlogCategory;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.article.ICategoryService;
import com.xuan.vo.article.CategorySortVO;
import jakarta.validation.Valid;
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

import java.util.List;

/**
 * 管理端分类接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/categories")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final ICategoryService categoryService;

    /**
     * 分页查询后台分类
     *
     * @param categoryPageQueryDTO 分类分页查询参数
     * @return 分类分页结果
     */
    @GetMapping
    @SaCheckPermission("blog:category:query")
    public Result<Page<BlogCategory>> pageCategories(@Valid @ModelAttribute CategoryPageQueryDTO categoryPageQueryDTO) {
        log.debug("分页查询后台分类，页码={}，每页条数={}", categoryPageQueryDTO.getPage(), categoryPageQueryDTO.getPageSize());
        return Result.ok(categoryService.pageCategories(categoryPageQueryDTO));
    }

    /**
     * 查询分类详情
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     */
    @GetMapping("/detail/{categoryId}")
    @SaCheckPermission("blog:category:query")
    public Result<BlogCategory> getCategoryById(
            @PathVariable Long categoryId) {
        log.debug("查询分类详情，分类 ID={}", categoryId);
        return Result.ok(categoryService.getCategoryById(categoryId));
    }

    /**
     * 新增分类
     *
     * @param categoryAddDTO 新增分类参数
     * @return 新增的分类
     */
    @PostMapping("/add")
    @SaCheckPermission("blog:category:create")
    @OperationLog(value = OperationType.CREATE, target = "blog:category", targetId = "#result.data.categoryId",
            fieldsKey = "categoryAddDTO", fields = {"categoryName", "slug", "description", "sortOrder", "status"})
    public Result<BlogCategory> addCategory(@Valid @RequestBody CategoryAddDTO categoryAddDTO) {
        BlogCategory category = categoryService.addCategory(categoryAddDTO);
        log.info("新增分类成功，分类 ID={}", category.getCategoryId());
        return Result.ok(category);
    }

    /**
     * 修改分类
     *
     * @param categoryId 分类 ID
     * @param categoryDTO 分类资料
     * @return 修改后的分类
     */
    @PutMapping("/update/{categoryId}")
    @SaCheckPermission("blog:category:update")
    @OperationLog(value = OperationType.UPDATE, target = "blog:category", targetId = "#categoryId",
            fieldsKey = "categoryDTO", fields = {"categoryName", "slug", "description", "sortOrder"})
    public Result<BlogCategory> updateCategory(
            @PathVariable Long categoryId,
            @Valid @RequestBody CategoryDTO categoryDTO) {
        BlogCategory category = categoryService.updateCategory(categoryId, categoryDTO);
        log.info("修改分类成功，分类 ID={}", categoryId);
        return Result.ok(category);
    }

    /**
     * 批量删除分类
     *
     * @param batchIdsDTO 分类 ID 列表
     * @return 操作结果
     */
    @PostMapping("/BatchDelete")
    @SaCheckPermission("blog:category:delete")
    @OperationLog(value = OperationType.DELETE, target = "blog:category", targetId = "#batchIdsDTO.ids")
    public Result<Void> batchDeleteCategories(@Valid @RequestBody BatchIdsDTO batchIdsDTO) {
        categoryService.batchDeleteCategories(batchIdsDTO.getIds());
        log.info("批量删除分类成功，数量={}", batchIdsDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量修改分类状态
     *
     * @param categoryStatusDTO 分类 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/BatchUpdateStatus")
    @SaCheckPermission("blog:category:update")
    @OperationLog(value = OperationType.STATUS, target = "blog:category", targetId = "#categoryStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateCategoryStatus(@Valid @RequestBody BinaryStatusDTO categoryStatusDTO) {
        categoryService.batchUpdateCategoryStatus(categoryStatusDTO.getIds(), categoryStatusDTO.getStatus());
        log.info("批量修改分类状态成功，数量={}，状态={}", categoryStatusDTO.getIds().size(), categoryStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 查询后台分类排序
     *
     * @return 包含隐藏分类的完整排序列表
     */
    @GetMapping("/sort-order")
    @SaCheckPermission({"blog:category:query", "blog:category:update"})
    public Result<List<CategorySortVO>> listCategorySortOrder() {
        log.debug("查询后台分类排序");
        return Result.ok(categoryService.listCategorySortOrder());
    }

    /**
     * 批量修改分类排序
     *
     * @param categoryOrderDTO 分类排序参数
     * @return 操作结果
     */
    @PutMapping("/BatchUpdateSortOrder")
    @SaCheckPermission("blog:category:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "blog:category", targetId = "#categoryOrderDTO.ids")
    public Result<Void> updateCategoryOrder(@Valid @RequestBody IdListDTO categoryOrderDTO) {
        categoryService.updateCategoryOrder(categoryOrderDTO.getIds());
        log.info("保存分类排序成功，数量={}", categoryOrderDTO.getIds().size());
        return Result.ok(null);
    }
}
