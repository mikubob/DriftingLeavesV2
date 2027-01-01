package xyz.xuan.server.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import xyz.xuan.pojo.entity.Visitor;

/**
 * 访客映射
 */
public interface VisitorMapper extends BaseMapper<Visitor> {

    /**
     * 按浏览器标识新增或更新访客，回填访客 ID
     *
     * @param visitor 本次访问的访客资料
     */
    void upsertVisitor(Visitor visitor);
}
