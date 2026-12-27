package com.xuan.mapper.article;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.article.BlogTag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 文章标签 Mapper。
 */
@Mapper
public interface TagMapper extends BaseMapper<BlogTag> {

    /**
     * 按主键顺序锁定所选记录，供批量操作检查目标是否齐全。
     *
     * @param ids 待检查的 ID 列表
     * @return 实际存在的 ID 列表
     */
    List<Long> selectIdsForUpdate(@Param("ids") List<Long> ids);
}
