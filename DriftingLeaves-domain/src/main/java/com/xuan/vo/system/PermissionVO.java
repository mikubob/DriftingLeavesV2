package com.xuan.vo.system;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 展示权限码、所属模块、启停状态和维护时间。
 */
@Data
@Builder
public class PermissionVO {

    /**
     * 权限 ID
     */
    private Long permissionId;

    /**
     * 权限码
     */
    private String permissionCode;

    /**
     * 权限显示名称
     */
    private String permissionName;

    /**
     * 所属业务模块
     */
    private String module;

    /**
     * 权限说明
     */
    private String description;

    /**
     * 权限状态，0停用、1启用
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
