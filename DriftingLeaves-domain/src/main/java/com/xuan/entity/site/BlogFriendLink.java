package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 保存友站的展示信息和申请审核状态。
 * URL协议及长度由应用校验。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("blog_friend_link")
public class BlogFriendLink extends BaseEntity {

    /**
     * 主键，友链 ID
     */
    @TableId(value = "link_id", type = IdType.AUTO)
    private Long linkId;

    /**
     * 当前绑定的申请账号 ID，未绑定时为空
     */
    private Long applicantId;

    /**
     * 来源：APPLICATION博客申请、ADMIN后台创建
     */
    private String source;

    /**
     * 友情链接显示名称
     */
    private String linkName;

    /**
     * 友情链接目标URL
     */
    private String url;

    /**
     * 友链站点头像或图标URL
     */
    private String avatar;

    /**
     * 友链站点简介
     */
    private String description;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0待审核 1展示 2驳回/下架
     */
    private Integer status;
}
