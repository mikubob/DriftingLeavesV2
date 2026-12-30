package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文章正文
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("article_content")
public class ArticleContent {

    // 文章 ID
    @TableId(type = IdType.INPUT)
    private Long articleId;

    // Markdown 原文
    private String contentMd;

    // 后端渲染并过滤后的 HTML
    private String contentHtml;
}
