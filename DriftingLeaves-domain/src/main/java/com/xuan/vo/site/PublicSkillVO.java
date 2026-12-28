package com.xuan.vo.site;

import lombok.Data;

/**
 * 展示简历中的技能名称、说明、图标和排序值。
 */
@Data
public class PublicSkillVO {

    /**
     * 技能 ID
     */
    private Long skillId;

    /**
     * 技能名称
     */
    private String name;

    /**
     * 技能说明
     */
    private String description;

    /**
     * 图标键或公开图片地址
     */
    private String icon;

    /**
     * 展示顺序
     */
    private Integer sortOrder;
}
