package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台动作权限资料
 */
@Data
public class PermissionVO {

    // 权限 ID
    private Long id;

    // 所属菜单 ID
    private Long menuId;

    // 操作权限码
    private String permissionKey;

    // 权限说明
    private String permissionDesc;

    // 权限状态，1 启用，0 禁用
    private Integer status;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
