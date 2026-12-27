package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 新增权限参数类 - 在权限资料中指定唯一的权限码。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PermissionCreateDTO extends PermissionUpdateDTO {

    /**
     * 后台入口使用独立权限码，其他权限按模块、资源和操作命名
     */
    @NotBlank
    @Size(max = 100)
    @Pattern(regexp = "admin:access|[a-z][a-z0-9_]*(:[a-z][A-Za-z0-9_]*){2}")
    private String permissionCode;

    /**
     * 新增时沿用完整的权限资料。
     *
     * @param description 权限说明，可为 null
     */
    @JsonCreator
    public PermissionCreateDTO(@JsonProperty(value = "description", required = true) Object description) {
        super(description);
    }
}
