package com.xuan.vo.article;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台标签资料，标签管理和文章回显共用同一组字段。
 */
@Data
public class TagVO {

    /**
     * 标签 ID
     */
    private Long tagId;

    /**
     * 标签名称
     */
    private String tagName;

    /**
     * 标签访问别名
     */
    private String slug;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最近一次修改时间
     */
    private LocalDateTime updateTime;
}
