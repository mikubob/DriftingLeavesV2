package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 配置站点展示的社交平台入口。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("home_social_link")
public class HomeSocialLink extends BaseEntity {

    /**
     * 主键，社交链接 ID
     */
    @TableId(value = "social_id", type = IdType.AUTO)
    private Long socialId;

    /**
     * 平台或链接名称
     */
    private String name;

    /**
     * 图标URL或前端白名单图标键，不存任意HTML
     */
    private String icon;

    /**
     * 社交链接；应用校验允许的协议
     */
    private String url;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    private Integer status;
}
