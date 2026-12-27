package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * <p>
 * 权限字典视图类 - 展示权限码、所属模块、启停状态和维护时间。
 * </p>
 */
@Data
@Builder
public class PermissionVO {

    /**
     * 权限ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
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
