package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 角色动作权限设置参数
 */
@Data
public class RolePermissionDTO {

    // 授权后的完整动作权限 ID 列表，空数组表示清空动作权限
    @NotNull
    private List<@NotNull @Positive Long> permissionIds;
}
