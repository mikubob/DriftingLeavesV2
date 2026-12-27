package com.xuan.mapper.stats;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.stats.BlogVisitor;
import org.apache.ibatis.annotations.Mapper;

/**
 * 访客 Mapper。
 */
@Mapper
public interface VisitorMapper extends BaseMapper<BlogVisitor> {

    /**
     * 按指纹新增或更新访客，保留首次访问时间及原封禁地址。
     *
     * @param visitor 本次访问资料
     */
    void saveVisit(BlogVisitor visitor);
}
