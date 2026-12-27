package com.xuan.entity.site;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 简历技能实体类 - 保存技能名称、描述和展示顺序。
 * 对应数据库表 {@code cv_skill}。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("cv_skill")
public class CvSkill extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，技能ID
     */
    @TableId(value = "skill_id", type = IdType.AUTO)
    private Long skillId;

    /**
     * 技能名称
     */
    @TableField("name")
    private String name;

    /**
     * 技能描述
     */
    @TableField("description")
    private String description;

    /**
     * 图标URL或前端白名单图标键
     */
    @TableField("icon")
    private String icon;

    /**
     * 排序值，数值越小越靠前
     */
    @TableField("sort_order")
    private Integer sortOrder;

    /**
     * 0隐藏 1展示
     */
    @TableField("status")
    private Integer status;
}
