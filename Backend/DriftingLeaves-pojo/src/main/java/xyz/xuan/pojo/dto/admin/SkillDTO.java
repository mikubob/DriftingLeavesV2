package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 新增和编辑简历技能
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SkillDTO extends IconDTO {

    // 所属技能分组 ID
    @NotNull
    @Positive
    private Long groupId;

    // 技能名称
    @NotBlank
    @Size(max = 64)
    private String name;

    // 技能说明，空表示不展示说明
    @Size(max = 500)
    private String description;

    // 熟练度百分比
    @NotNull
    @Min(0)
    @Max(100)
    private Integer proficiency;
}
