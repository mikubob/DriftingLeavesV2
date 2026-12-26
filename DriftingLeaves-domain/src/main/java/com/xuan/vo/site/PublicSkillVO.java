package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

/**
 * 公开简历技能。
 */
@Data
public class PublicSkillVO {

    /** 技能ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long skillId;

    /** 技能名称。 */
    private String name;

    /** 技能说明。 */
    private String description;

    /** 图标键或公开图片地址。 */
    private String icon;

    /** 展示顺序。 */
    private Integer sortOrder;
}
