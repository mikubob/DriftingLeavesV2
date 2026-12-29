package com.xuan.entity.system;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xuan.entity.base.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 定义后端接口和业务操作使用的权限码。
 * 不依赖前端菜单是否存在或可见。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_permission")
public class SysPermission extends BaseEntity {

    /**
     * 主键，权限 ID
     */
    @TableId(value = "permission_id", type = IdType.AUTO)
    private Long permissionId;

    /**
     * 模块:资源:动作；后端注解/鉴权使用，多个接口可复用
     */
    private String permissionCode;

    /**
     * 权限显示名称
     */
    private String permissionName;

    /**
     * 所属业务模块，如admin、blog、sys
     */
    private String module;

    /**
     * 权限用途及使用说明
     */
    private String description;

    /**
     * 0禁用 1启用
     */
    private Integer status;
}
