package com.xuan.vo.site;

import lombok.Data;

/**
 * 展示已启用的社交平台入口及其排序值。
 */
@Data
public class PublicSocialVO {

    /**
     * 社交链接 ID
     */
    private Long socialId;

    /**
     * 链接名称
     */
    private String name;

    /**
     * 图标键或公开图片地址
     */
    private String icon;

    /**
     * 跳转地址
     */
    private String url;

    /**
     * 展示顺序
     */
    private Integer sortOrder;
}
