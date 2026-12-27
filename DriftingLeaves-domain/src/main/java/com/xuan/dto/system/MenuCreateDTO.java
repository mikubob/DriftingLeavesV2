package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 新增菜单参数类 - 在菜单资料中指定创建后不可修改的菜单编码。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MenuCreateDTO extends MenuUpdateDTO {

    /**
     * 创建后不可修改的菜单编码
     */
    @NotNull
    @Pattern(regexp = "[A-Za-z0-9:_-]{1,64}")
    private String menuCode;

    /**
     * 新增时沿用完整的菜单资料。
     *
     * @param parentId 父节点 ID，根级传 null
     * @param routeName 路由名，按钮传 null
     * @param path 路由路径，按钮传 null
     * @param component 组件键，按钮传 null
     * @param icon 图标键，可为 null
     * @param permissionId 关联权限 ID，目录传 null
     */
    @JsonCreator
    public MenuCreateDTO(
            @JsonProperty(value = "parentId", required = true) Object parentId,
            @JsonProperty(value = "routeName", required = true) Object routeName,
            @JsonProperty(value = "path", required = true) Object path,
            @JsonProperty(value = "component", required = true) Object component,
            @JsonProperty(value = "icon", required = true) Object icon,
            @JsonProperty(value = "permissionId", required = true) Object permissionId) {
        super(parentId, routeName, path, component, icon, permissionId);
    }

    /**
     * 设置菜单编码，不接受数字或布尔值。
     *
     * @param menuCode 菜单编码
     */
    public void setMenuCode(Object menuCode) {
        this.menuCode = text(menuCode);
    }
}
