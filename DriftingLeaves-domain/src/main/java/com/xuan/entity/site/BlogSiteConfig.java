package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 站点配置实体类 - 通过配置键读取对应的 JSON 配置内容。
 * 对应数据库表 {@code blog_site_config}。不保存数据库/邮件/对象存储密码。
 * 整份表单保存，可选字段传 null 时清空原值。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_site_config")
public class BlogSiteConfig implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，唯一配置键，如site、comment
     */
    @TableId(value = "config_key", type = IdType.INPUT)
    private String configKey;

    /**
     * JSON格式的配置内容
     */
    @TableField("config_value")
    private String configValue;

    /**
     * 配置项用途说明
     */
    @TableField(value = "description", updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /**
     * 仅显式标记1的配置可返回前台
     */
    @TableField("is_public")
    private Integer isPublic;

    /**
     * 最后更新时间，新增和更新实体时自动填充
     */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
