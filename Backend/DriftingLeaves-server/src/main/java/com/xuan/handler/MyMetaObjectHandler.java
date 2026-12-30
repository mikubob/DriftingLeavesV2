package com.xuan.handler;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 自动填充公共时间字段
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");

    /**
     * 填充创建时间和更新时间
     *
     * @param metaObject 实体元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now(BEIJING);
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
        // 先查询再更新时，实体中可能保留旧的更新时间
        boolean autoUpdate = findTableInfo(metaObject).getFieldList().stream()
                .anyMatch(field -> field.isWithUpdateFill() && "updateTime".equals(field.getProperty()));
        if (autoUpdate) {
            setFieldValByName("updateTime", LocalDateTime.now(BEIJING), metaObject);
        }
    }
}
