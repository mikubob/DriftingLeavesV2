package com.xuan.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xuan.entity.BlogVisitor;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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

    /**
     * 在采集事务中锁定并读取合并后的访客 ID，供浏览明细关联。
     *
     * @param fingerprint 访客统计指纹
     * @return 访客 ID
     */
    Long selectVisitorId(@Param("fingerprint") String fingerprint);
}
