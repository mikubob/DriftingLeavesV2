package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增或编辑动作权限
 */
@Data
public class PermissionDTO {

    // 所属菜单 ID
    @NotNull
    @Positive
    private Long menuId;

    // 操作权限码，禁止 Sa-Token 通配授权
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = "[^*]+")
    private String permissionKey;

    // 权限说明
    @NotBlank
    @Size(max = 100)
    private String permissionDesc;
}
