package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 设置角色的动作权限
 */
@Data
public class RolePermissionDTO {

    // 完整的动作权限 ID 列表，空数组表示清空
    @NotNull
    private List<@NotNull @Positive Long> permissionIds;
}
