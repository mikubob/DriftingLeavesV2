package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogCategory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章分类 Mapper。
 */
@Mapper
public interface CategoryMapper extends BaseMapper<BlogCategory> {

    /**
     * 按列表下标批量更新分类排序值。
     *
     * @param categoryIds 按目标顺序排列的全部分类 ID
     */
    void updateCategoryOrder(@Param("categoryIds") List<Long> categoryIds);
}
