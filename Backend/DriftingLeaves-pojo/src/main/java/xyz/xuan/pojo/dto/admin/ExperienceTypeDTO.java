package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 经历类型新增和编辑表单
 */
@Data
public class ExperienceTypeDTO {

    // 类型名称
    @NotBlank
    @Size(max = 64)
    private String name;
}
