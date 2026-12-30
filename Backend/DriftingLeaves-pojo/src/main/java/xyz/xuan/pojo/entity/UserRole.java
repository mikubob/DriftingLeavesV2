package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户与角色关联
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserRole {

    // 关联 ID
    private Long id;

    // 用户 ID
    private Long userId;

    // 角色 ID
    private Long roleId;
}
