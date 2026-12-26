package com.xuan.handler;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 时间自动填充处理器 - 在 MyBatis-Plus 写入实体时维护创建时间和更新时间。
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    private final Clock databaseClock;

    /**
     * 初始化实体时间字段填充处理器。
     *
     * @param databaseClock 使用数据库连接时区的时钟
     */
    public MyMetaObjectHandler(Clock databaseClock) {
        this.databaseClock = databaseClock;
    }

    /**
     * 按默认数据库连接时区取当前时间，精度与 DATETIME(3) 一致。
     *
     * @return 数据库时区下精确到毫秒的时间
     */
    private LocalDateTime now() {
        return LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS);
    }

    /**
     * 插入时使用同一时间补齐空字段，保留调用方已指定的值。
     *
     * @param metaObject 封装待新增实体的元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime time = now();
        strictInsertFill(metaObject, "createTime", LocalDateTime.class, time);
        strictInsertFill(metaObject, "updateTime", LocalDateTime.class, time);
    }

    /**
     * 更新时覆盖旧的更新时间，保持数据库中的创建时间不变。
     *
     * @param metaObject 封装待更新实体的元对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        // 查询后再更新的实体已有旧值，仍需覆盖。
        if (metaObject.hasSetter("updateTime")) {
            setFieldValByName("updateTime", now(), metaObject);
        }
    }
}
