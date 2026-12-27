package com.xuan.service.article;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.article.CategoryAddDTO;
import com.xuan.dto.article.CategoryDTO;
import com.xuan.dto.article.CategoryPageQueryDTO;
import com.xuan.entity.article.BlogCategory;
import com.xuan.vo.article.CategorySortVO;

import java.util.List;

/**
 * 分类服务接口。
 */
public interface ICategoryService extends IService<BlogCategory> {

    /**
     * 分页查询后台分类。
     *
     * @param queryDTO 分类分页查询参数
     * @return 分类分页结果
     */
    Page<BlogCategory> pageCategories(CategoryPageQueryDTO queryDTO);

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
     * 修改分类。
     *
     * @param categoryId 分类 ID
     * @param categoryDTO 分类资料
     * @return 修改后的分类
     */
    BlogCategory updateCategory(Long categoryId, CategoryDTO categoryDTO);

    /**
     * 批量删除分类。
     *
     * @param ids 分类 ID 列表
     */
    void batchDeleteCategories(List<Long> ids);

    /**
     * 批量修改分类状态。
     *
     * @param ids 分类 ID 列表
     * @param status 目标状态，0 隐藏、1 展示
     */
    void batchUpdateStatus(List<Long> ids, Integer status);

    /**
     * 查询后台分类排序。
     *
     * @return 包含隐藏分类的完整排序列表
     */
    List<CategorySortVO> listCategorySortOrder();

    /**
     * 批量修改分类排序。
     *
     * @param ids 按目标顺序排列的全部分类 ID
     */
    void batchUpdateSortOrder(List<Long> ids);
}
