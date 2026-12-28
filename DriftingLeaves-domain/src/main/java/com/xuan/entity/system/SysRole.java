package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import java.io.Serial;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 记录角色标识、启用状态和数据访问范围。
 * 角色之间不按权重隐式继承权限。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_role")
public class SysRole extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，角色 ID
     */
    @TableId(value = "role_id", type = IdType.AUTO)
    private Long roleId;

    /**
     * 稳定角色码，不带ROLE_前缀
     */
    @TableField("role_code")
    private String roleCode;

    /**
     * 角色显示名称
     */
    @TableField("role_name")
    private String roleName;

    /**
     * 角色说明
     */
    @TableField("description")
    private String description;

    /**
     * ALL全部 SELF本人；按授予当前权限的角色计算
     */
    @TableField("data_scope")
    private String dataScope;

    /**
     * 0禁用 1启用
     */
    @TableField("status")
    private Integer status;
}
