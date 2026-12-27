package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 社交链接实体类 - 配置站点展示的社交平台入口。
 * 对应数据库表 {@code home_social_link}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("home_social_link")
public class HomeSocialLink extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，社交链接ID
     */
    @TableId(value = "social_id", type = IdType.AUTO)
    private Long socialId;

    /**
     * 平台或链接名称
     */
    @TableField("name")
    private String name;

    /**
     * 图标URL或前端白名单图标键，不存任意HTML
     */
    @TableField("icon")
    private String icon;

    /**
     * 社交链接；应用校验允许的协议
     */
    @TableField("url")
    private String url;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    @TableField("status")
    private Integer status;
}
