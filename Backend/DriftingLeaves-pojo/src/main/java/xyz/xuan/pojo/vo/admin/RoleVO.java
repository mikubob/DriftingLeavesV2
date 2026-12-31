package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台角色列表项
 */
@Data
public class RoleVO {

    // 角色 ID
    private Long id;

    // 角色名称
    private String roleName;

    // 唯一角色标识
    private String roleKey;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 角色备注
    private String remark;

    // 角色状态，1 启用，0 禁用
    private Integer status;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
