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
 * 友情链接实体类 - 保存友站的展示信息和申请审核状态。
 * 对应数据库表 {@code blog_friend_link}。URL协议及长度由应用校验。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_friend_link")
public class BlogFriendLink extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，友链ID
     */
    @TableId(value = "link_id", type = IdType.AUTO)
    private Long linkId;

    /**
     * 当前绑定的申请账号ID，未绑定时为空
     */
    @TableField("applicant_id")
    private Long applicantId;

    /**
     * 来源：APPLICATION博客申请、ADMIN后台创建
     */
    @TableField("source")
    private String source;

    /**
     * 友情链接显示名称
     */
    @TableField("link_name")
    private String linkName;

    /**
     * 友情链接目标URL
     */
    @TableField("url")
    private String url;

    /**
     * 友链站点头像或图标URL
     */
    @TableField("avatar")
    private String avatar;

    /**
     * 友链站点简介
     */
    @TableField("description")
    private String description;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0待审核 1展示 2驳回/下架
     */
    @TableField("status")
    private Integer status;
}
