package com.xuan.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按权限 ID、关键词、模块和状态筛选权限字典。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PermissionQueryDTO extends CatalogQueryDTO {

    /**
     * 所属模块
     */
    @Pattern(regexp = "[a-z][a-z0-9_]{0,31}")
    private String module;
}
