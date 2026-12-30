package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 简历技能分组
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SkillGroup extends BaseEntity {

    // 技能分组 ID
    private Long id;

    // 分组名称
    private String name;

    // 分组显示顺序，数值越小越靠前
    private Integer orderNum;
}
