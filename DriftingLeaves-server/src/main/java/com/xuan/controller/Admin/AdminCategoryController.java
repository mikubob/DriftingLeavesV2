package com.xuan.controller.Admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.result.Result;
import com.xuan.service.ICategoryService;
import com.xuan.vo.AdminCategoryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端分类相关接口controller
 */
@RestController
@RequestMapping("/admin/categories")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final ICategoryService categoryService;

    /**
     * 查询全部分类
     *
     * @return 分类列表，包含隐藏分类
     */
    @GetMapping
    @SaCheckPermission("blog:category:query")
    public Result<List<AdminCategoryVO>> listCategories() {
        return Result.ok(categoryService.listCategories());
    }
}
