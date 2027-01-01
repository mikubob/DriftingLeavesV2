package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;

import java.util.List;

/**
 * 文章分类管理服务
 */
public interface CategoryService extends IService<Category> {

    /**
     * 分页查询后台分类
     *
     * @param categoryQueryDTO 分页和筛选条件
     * @return 带关联文章数的分类分页结果
     */
    PageResult<CategoryTagVO> getCategoryPage(CategoryTagQueryDTO categoryQueryDTO);

    /**
     * 查询后台分类详情
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     */
    CategoryTagVO getCategoryDetail(Long categoryId);

    /**
     * 新增默认显示的分类
     *
     * @param categoryDTO 分类表单
     * @return 新增分类的 ID
     */
    Long addCategory(CategoryTagDTO categoryDTO);

    /**
     * 编辑分类名称和别名
     *
     * @param categoryId  分类 ID
     * @param categoryDTO 分类表单
     */
    void updateCategory(Long categoryId, CategoryTagDTO categoryDTO);

    /**
     * 调整指定分类的显示顺序
     *
     * @param items 分类排序项
     */
    void updateCategoryOrder(List<OrderItemDTO> items);

    /**
     * 批量设置分类的显示状态
     *
     * @param categoryIds 分类 ID 列表
     * @param isVisible   0 隐藏，1 显示
     */
    void updateCategoryVisibility(List<Long> categoryIds, Integer isVisible);

    /**
     * 解除文章关联并批量删除分类
     *
     * @param categoryIds 分类 ID 列表
     */
    void deleteCategories(List<Long> categoryIds);
}
