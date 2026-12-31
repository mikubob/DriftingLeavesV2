package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增或编辑角色资料
 */
@Data
public class RoleDTO {

    // 角色名称
    @NotBlank
    @Size(max = 64)
    private String roleName;

    // 唯一角色标识
    @NotBlank
    @Size(max = 64)
    private String roleKey;

    // 显示顺序，数值越小越靠前
    @NotNull
    private Integer orderNum;

    // 角色备注，传 null 清空
    @Size(max = 255)
    private String remark;
}
