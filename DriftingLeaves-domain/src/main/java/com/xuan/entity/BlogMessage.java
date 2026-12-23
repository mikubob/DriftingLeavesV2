package com.xuan.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 留言实体类 - 保存独立留言板中的留言和回复关系。
 * 对应数据库表 {@code blog_message}。物理删除目标及全部子回复，管理员身份实时鉴权。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_message")
public class BlogMessage extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，留言ID
     */
    @TableId(value = "message_id", type = IdType.AUTO)
    private Long messageId;

    /**
     * 留言或回复作者，从当前登录会话读取
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 被回复的留言ID；创建后不可修改，应用防止环
     */
    @TableField("parent_id")
    private Long parentId;

    /**
     * 所属会话根留言ID；根留言为NULL，回复指向顶层根留言ID
     */
    @TableField("root_id")
    private Long rootId;

    /**
     * 纯文本或Markdown原文
     */
    @TableField("content")
    private String content;

    /**
     * 发布时的省市或国家，不含完整IP
     */
    @TableField("location")
    private String location;

    /**
     * 发布时的操作系统类型
     */
    @TableField("user_agent_os")
    private String userAgentOs;

    /**
     * 发布时的浏览器类型
     */
    @TableField("user_agent_browser")
    private String userAgentBrowser;

    /**
     * 0纯文本 1Markdown；输出由应用安全渲染
     */
    @TableField("content_format")
    private Integer contentFormat;

    /**
     * 0公开 1悄悄话；仅本人及获授ALL管理权限者可读，回复继承私密范围
     */
    @TableField("is_secret")
    private Integer isSecret;

    /**
     * 是否请求回复邮件通知；应用另行验证收件邮箱
     */
    @TableField("notify_reply")
    private Integer notifyReply;

    /**
     * 0待审核 1通过 2驳回
     */
    @TableField("status")
    private Integer status;

    /**
     * 历史作者编辑时间；新留言不再支持编辑
     */
    @TableField("edited_at")
    private LocalDateTime editedAt;
}
