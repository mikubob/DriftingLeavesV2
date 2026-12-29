package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 记录用户获授的角色及授权时间。
 * 复合主键防重复授权。
 * 复合主键为 user_id、role_id，按主键操作时须同时指定全部键列。
 */
@Data
@TableName("sys_user_role")
public class SysUserRole {

    /**
     * 用户 ID
     */
    private Long userId;

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 用户获授该角色的时间，插入时自动填充，后续更新保留原值
     */
    @TableField(value = "create_time", fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
