package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogCategory;
import com.xuan.vo.CategorySortVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章分类 Mapper。
 */
@Mapper
public interface CategoryMapper extends BaseMapper<BlogCategory> {

    /**
     * 按主键顺序锁定所选记录，供批量操作检查目标是否齐全。
     *
     * @param ids 待检查的 ID 列表
     * @return 实际存在的 ID 列表
     */
    List<Long> selectIdsForUpdate(@Param("ids") List<Long> ids);

    /**
     * 按当前展示顺序锁定全部分类。
     *
     * @return 按排序值和分类 ID 升序排列的全部分类 ID
     */
    List<Long> selectOrderedIdsForUpdate();

    /**
     * 清空文章对所选分类的引用。
     *
     * @param ids 需要解除文章关联的分类 ID 列表
     */
    void clearArticleCategoryIds(@Param("ids") List<Long> ids);

    /**
     * 按排序值、分类 ID 升序查询全部分类。
     *
     * @return 包含隐藏分类的排序列表
     */
    List<CategorySortVO> listCategorySortOrder();

    /**
     * 按列表下标批量更新分类排序值。
     *
     * @param ids 按目标顺序排列的全部分类 ID
     */
    void updateOrder(@Param("ids") List<Long> ids);
}
