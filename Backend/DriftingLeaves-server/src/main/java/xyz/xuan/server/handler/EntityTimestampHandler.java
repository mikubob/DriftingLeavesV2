package xyz.xuan.server.handler;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;
import xyz.xuan.pojo.entity.BaseEntity;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 自动填充公共时间字段
 */
@Component
@RequiredArgsConstructor
public class EntityTimestampHandler implements MetaObjectHandler {

    private final Clock clock;

    /**
     * 填充创建时间和更新时间
     *
     * @param metaObject 实体元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now(clock);
        strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
    }

    /**
     * 刷新更新时间
     *
     * @param metaObject 实体元对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 文章修改时间由保存操作维护，不参与通用更新
        if (metaObject.getOriginalObject() instanceof BaseEntity entity) {
            entity.setUpdateTime(LocalDateTime.now(clock));
        }
    }
}
