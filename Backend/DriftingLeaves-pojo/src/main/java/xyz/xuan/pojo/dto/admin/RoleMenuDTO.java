package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 角色菜单授权参数
 */
@Data
public class RoleMenuDTO {

    // 授权后的完整菜单 ID 列表，空数组表示清空菜单授权
    @NotNull
    private List<@NotNull @Positive Long> menuIds;
}
