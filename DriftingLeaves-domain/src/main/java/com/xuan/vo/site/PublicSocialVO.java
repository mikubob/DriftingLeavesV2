package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 公开社交链接。
 */
@Data
public class PublicSocialVO {

    /** 社交链接ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long socialId;

    /** 链接名称。 */
    private String name;

    /** 图标键或公开图片地址。 */
    private String icon;

    /** 跳转地址。 */
    private String url;

    /** 展示顺序。 */
    private Integer sortOrder;
}
