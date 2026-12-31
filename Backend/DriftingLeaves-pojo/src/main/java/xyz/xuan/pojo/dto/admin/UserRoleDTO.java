package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.util.List;

/**
 * 用户角色设置参数
 */
@Data
public class UserRoleDTO {

    // 最终保留的角色 ID 列表，空数组表示清空角色
    @NotNull
    private List<@NotNull @Positive Long> roleIds;
}
