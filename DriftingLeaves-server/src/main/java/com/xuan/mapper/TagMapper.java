package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogTag;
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

    /**
     * 删除文章与所选标签的关联。
     *
     * @param ids 待删除的标签 ID 列表
     */
    void deleteArticleTagRelations(@Param("ids") List<Long> ids);
}
