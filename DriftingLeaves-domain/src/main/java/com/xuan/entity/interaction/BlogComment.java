package com.xuan.entity.interaction;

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
 * 记录文章下的评论、回复层级和审核状态。
 * 删除时物理删除目标及全部子回复。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("blog_comment")
public class BlogComment extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，评论 ID
     */
    @TableId(value = "comment_id", type = IdType.AUTO)
    private Long commentId;

    /**
     * 所属文章 ID，关联blog_article.article_id
     */
    @TableField("article_id")
    private Long articleId;

    /**
     * 仅登录用户评论
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 被回复的评论 ID，必须属于同一文章
     */
    @TableField("parent_id")
    private Long parentId;

    /**
     * 所属会话根评论 ID；根评论为NULL，回复指向同文章顶层根评论 ID
     */
    @TableField("root_id")
    private Long rootId;

    /**
     * 纯文本或经过白名单过滤的内容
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
     * 0待审核 1通过 2驳回
     */
    @TableField("status")
    private Integer status;
}
