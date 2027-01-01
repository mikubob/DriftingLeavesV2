package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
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
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.BatchOrderDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.CategoryService;

/**
 * 分类管理接口
 */
@RestController("adminCategoryController")
@RequestMapping("/admin/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 分页浏览或搜索分类
     *
     * @param categoryQueryDTO 分页和筛选条件
     * @return 分类分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:list")
    public ResponseResult<PageResult<CategoryTagVO>> getCategoryPage(@Valid CategoryTagQueryDTO categoryQueryDTO) {
        return ResponseResult.ok(categoryService.getCategoryPage(categoryQueryDTO));
    }

    /**
     * 查询分类详情
     *
     * @param id 分类 ID
     * @return 分类详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:details")
    public ResponseResult<CategoryTagVO> getCategoryDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(categoryService.getCategoryDetail(id));
    }

    /**
     * 新增分类
     *
     * @param categoryDTO 分类表单
     * @return 新增分类的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:add")
    @LogOperation(action = OperationType.ADD, targetType = "分类")
    public ResponseResult<Long> addCategory(@Valid @RequestBody CategoryTagDTO categoryDTO) {
        Long categoryId = categoryService.addCategory(categoryDTO);
        return ResponseResult.ok(categoryId);
    }

    /**
     * 编辑分类名称和别名
     *
     * @param id          分类 ID
     * @param categoryDTO 分类表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "分类")
    public ResponseResult<Void> updateCategory(@PathVariable @Positive Long id,
                                               @Valid @RequestBody CategoryTagDTO categoryDTO) {
        categoryService.updateCategory(id, categoryDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整分类的显示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "分类")
    public ResponseResult<Void> updateCategoryOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        categoryService.updateCategoryOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏分类
     *
     * @param visibleDTO 分类 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "分类")
    public ResponseResult<Void> updateCategoryVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        categoryService.updateCategoryVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除分类
     *
     * @param batchIdDTO 待删除的分类 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:category:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "分类")
    public ResponseResult<Void> deleteCategories(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        categoryService.deleteCategories(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
