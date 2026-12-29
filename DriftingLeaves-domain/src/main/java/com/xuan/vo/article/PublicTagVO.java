package com.xuan.vo.article;

import lombok.Data;

/**
 * 文章标签的公开字段。
 */
@Data
public class PublicTagVO {

    /**
     * 标签 ID
     */
    private Long tagId;

    /**
     * 标签名称
     */
    private String tagName;

    /**
     * 区分大小写的标签别名
     */
    private String slug;
}
