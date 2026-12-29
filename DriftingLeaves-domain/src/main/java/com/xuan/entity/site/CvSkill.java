package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 保存技能名称、描述和展示顺序。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cv_skill")
public class CvSkill extends BaseEntity {

    /**
     * 主键，技能 ID
     */
    @TableId(value = "skill_id", type = IdType.AUTO)
    private Long skillId;

    /**
     * 技能名称
     */
    private String name;

    /**
     * 技能描述
     */
    private String description;

    /**
     * 图标URL或前端白名单图标键
     */
    private String icon;

    /**
     * 排序值，数值越小越靠前
     */
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    private Integer status;
}
