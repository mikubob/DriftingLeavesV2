package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 设置角色的菜单
 */
@Data
public class RoleMenuDTO {

    // 完整的菜单 ID 列表，空数组表示清空
    @NotNull
    private List<@NotNull @Positive Long> menuIds;
}
