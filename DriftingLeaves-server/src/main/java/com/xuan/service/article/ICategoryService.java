package com.xuan.service.article;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.entity.article.BlogCategory;
import com.xuan.vo.article.CategorySortVO;

import java.util.List;

/**
 * 分类服务接口。
 */
public interface ICategoryService {

    /**
     * 分页查询后台分类。
     *
     * @param categoryPageQueryDTO 分类分页查询参数
     * @return 分类分页结果
     */
    Page<BlogCategory> pageCategories(CategoryPageQueryDTO categoryPageQueryDTO);

    /**
     * 查询分类详情。
     *
     * @param categoryId 分类 ID
     * @return 分类详情
     */
    BlogCategory getCategoryById(Long categoryId);

    /**
     * 新增分类。
     *
     * @param categoryAddDTO 新增分类参数
     * @return 新增的分类
     */
    BlogCategory addCategory(CategoryAddDTO categoryAddDTO);

    /**
     * 修改分类资料，介绍传 null 时清空，原展示状态不变。
     *
     * @param categoryId 分类 ID
     * @param categoryDTO 分类资料
     * @return 修改后的分类
     */
    BlogCategory updateCategory(Long categoryId, CategoryDTO categoryDTO);

    /**
     * 批量删除分类并解除文章关联，保留文章。任一分类缺失时整批回滚。
     *
     * @param categoryIds 分类 ID 列表
     */
    void batchDeleteCategories(List<Long> categoryIds);

    /**
     * 只修改展示状态有变化的分类，目标缺失时整批回滚。
     *
     * @param categoryIds 分类 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    void batchUpdateCategoryStatus(List<Long> categoryIds, Integer status);

    /**
     * 查询后台分类排序。
     *
     * @return 包含隐藏分类的完整排序列表
     */
    List<CategorySortVO> listCategorySortOrder();

    /**
     * 提交含隐藏分类在内的全部分类 ID，每项恰好一次。即使顺序不变也从 0 重新编号。
     *
     * @param categoryIds 按目标顺序排列的全部分类 ID
     */
    void updateCategoryOrder(List<Long> categoryIds);
}
