package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 指定角色可以访问的菜单和按钮。
 * 配置时同时选择祖先节点。
 * 复合主键为 role_id、menu_id，按主键操作时须同时指定全部键列。
 */
@Data
@TableName("sys_role_menu")
public class SysRoleMenu {

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 菜单 ID
     */
    private Long menuId;

    /**
     * 角色获授该菜单的时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
