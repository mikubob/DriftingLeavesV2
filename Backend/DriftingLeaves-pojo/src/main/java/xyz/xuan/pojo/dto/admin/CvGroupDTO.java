package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 经历类型和技能分组的新增与编辑表单
 */
@Data
public class CvGroupDTO {

    // 分组名称
    @NotBlank
    @Size(max = 64)
    private String name;
}
