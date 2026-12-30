package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 简历经历类型
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ExperienceType extends BaseEntity {

    // 经历类型 ID
    private Long id;

    // 类型名称
    private String name;

    // 类型显示顺序，数值越小越靠前
    private Integer orderNum;
}
