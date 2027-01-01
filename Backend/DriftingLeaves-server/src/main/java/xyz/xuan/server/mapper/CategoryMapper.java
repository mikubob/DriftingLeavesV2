package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.entity.Category;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;

/**
 * 文章分类映射
 */
public interface CategoryMapper extends BaseMapper<Category> {

    /**
     * 分页查询分类和关联文章数
     *
     * @param page             分页参数
     * @param categoryQueryDTO 筛选条件
     * @return 分类分页结果
     */
    Page<CategoryTagVO> selectCategoryPage(Page<CategoryTagVO> page,
                                           @Param("query") CategoryTagQueryDTO categoryQueryDTO);

    /**
     * 查询分类详情和关联文章数
     *
     * @param categoryId 分类 ID
     * @return 分类详情，不存在时为空
     */
    CategoryTagVO selectCategoryDetail(@Param("categoryId") Long categoryId);
}
