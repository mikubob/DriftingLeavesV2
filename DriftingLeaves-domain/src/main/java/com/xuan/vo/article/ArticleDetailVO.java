package com.xuan.vo.article;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 编辑器在列表字段外还需要正文和表单选中的 ID。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleDetailVO extends ArticleRowVO {

    /**
     * 编辑器使用的 Markdown 原文
     */
    private String markdownContent;

    /**
     * 当前分类 ID，未分类时为空
     */
    private Long categoryId;

    /**
     * 表单已选标签 ID，无标签时返回空列表
     */
    private List<Long> tagIds;
}
