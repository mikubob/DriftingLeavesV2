package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 记录明确授予角色的后端操作权限。
 * 不从角色菜单表推导。
 * 复合主键为 role_id、permission_id，按主键操作时须同时指定全部键列。
 */
@Data
@TableName("sys_role_permission")
public class SysRolePermission {

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 权限 ID
     */
    private Long permissionId;

    /**
     * 角色获授该权限的时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
