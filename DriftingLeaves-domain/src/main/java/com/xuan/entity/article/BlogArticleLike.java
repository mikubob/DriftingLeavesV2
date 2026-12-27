package com.xuan.entity.article;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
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
 * 文章点赞实体类 - 记录登录用户与文章之间的点赞关系。
 * 对应数据库表 {@code blog_article_like}。取消点赞物理删除。
 * 复合主键为 article_id、user_id，按主键操作时须同时指定全部键列。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@TableName("blog_article_like")
public class BlogArticleLike implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 被点赞的文章ID
     */
    @TableField("article_id")
    private Long articleId;

    /**
     * 点赞用户ID
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 点赞时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
