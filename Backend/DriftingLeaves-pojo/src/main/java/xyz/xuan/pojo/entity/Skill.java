package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 简历技能
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("skill")
public class Skill extends BaseEntity {

    // 技能 ID
    private Long id;

    // 所属技能分组 ID
    private Long groupId;

    // 技能名称
    private String name;

    // 技能说明
    private String description;

    // 熟练度百分比，0 到 100
    private Integer proficiency;

    // 1 前端内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或自定义图标 OSS 对象键
    private String icon;

    // 组内显示顺序，数值越小越靠前
    private Integer orderNum;

    // 是否在 CV 展示，1 显示，0 隐藏
    private Integer isVisible;
}
