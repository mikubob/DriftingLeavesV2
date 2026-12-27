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
 * <p>
 * 权限实体类 - 定义后端接口和业务操作使用的权限码。
 * 对应数据库表 {@code sys_permission}。不依赖前端菜单是否存在或可见。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("sys_permission")
public class SysPermission extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 主键，权限ID
     */
    @TableId(value = "permission_id", type = IdType.AUTO)
    private Long permissionId;

    /**
     * 模块:资源:动作；后端注解/鉴权使用，多个接口可复用
     */
    @TableField("permission_code")
    private String permissionCode;

    /**
     * 权限显示名称
     */
    @TableField("permission_name")
    private String permissionName;

    /**
     * 所属业务模块，如admin、blog、sys
     */
    @TableField("module")
    private String module;

    /**
     * 权限用途及使用说明
     */
    @TableField("description")
    private String description;

    /**
     * 0禁用 1启用
     */
    @TableField("status")
    private Integer status;
}
