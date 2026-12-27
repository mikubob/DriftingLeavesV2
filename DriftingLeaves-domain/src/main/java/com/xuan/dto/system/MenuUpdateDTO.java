package com.xuan.dto.system;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 菜单编辑参数类 - 接收完整的菜单资料，编辑时不允许更改菜单编码。
 * </p>
 */
@Data
public class MenuUpdateDTO {

    /**
     * 父节点ID，根级为空
     */
    private final Long parentId;

    /**
     * 菜单名称
     */
    @NotBlank
    @Size(max = 64)
    private String menuName;

    /**
     * 节点类型，D 目录、M 页面、B 按钮
     */
    @NotNull
    @Pattern(regexp = "[DMB]")
    private String menuType;

    /**
     * 前端路由名
     */
    @Pattern(regexp = "[A-Za-z][A-Za-z0-9_]{0,63}")
    private final String routeName;

    /**
     * 站内路由路径
     */
    @Pattern(regexp = "/(?!/)[A-Za-z0-9/_-]{0,254}")
    private final String path;

    /**
     * 前端组件注册键
     */
    private final String component;

    /**
     * 菜单图标键
     */
    private final String icon;

    /**
     * 页面或按钮对应的权限ID
     */
    private final Long permissionId;

    /**
     * 同级排序值
     */
    @NotNull
    private Integer sortOrder;

    /**
     * 是否在导航中显示
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isVisible;

    /**
     * 是否缓存页面
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer keepAlive;

    /**
     * 菜单状态，0停用、1启用
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 完整保存时，可空字段也要显式提交。
     *
     * @param parentId 父节点 ID，根级传 null
     * @param routeName 路由名，按钮传 null
     * @param path 路由路径，按钮传 null
     * @param component 组件键，按钮传 null
     * @param icon 图标键，可为 null
     * @param permissionId 关联权限 ID，目录传 null
     */
    @JsonCreator
    public MenuUpdateDTO(
            @JsonProperty(value = "parentId", required = true) Object parentId,
            @JsonProperty(value = "routeName", required = true) Object routeName,
            @JsonProperty(value = "path", required = true) Object path,
            @JsonProperty(value = "component", required = true) Object component,
            @JsonProperty(value = "icon", required = true) Object icon,
            @JsonProperty(value = "permissionId", required = true) Object permissionId) {
        this.parentId = parseId(parentId);
        this.routeName = text(routeName);
        this.path = text(path);
        this.component = text(component);
        this.icon = text(icon);
        this.permissionId = parseId(permissionId);
    }

    /**
     * 校验菜单表单和排序使用的可空 ID。
     *
     * @param id 正整数字符串或 null
     * @return 数据库主键，未指定时为空
     */
    static Long parseId(Object id) {
        if (id == null) {
            return null;
        }
        if (!(id instanceof String value) || !value.matches("[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("请提交正整数 ID 字符串");
        }
        return Long.valueOf(value);
    }

    /**
     * 文本字段不接受数字或布尔值。
     *
     * @param value 可空的文本字段
     * @return 原始文本或 null
     */
    static String text(Object value) {
        if (value != null && !(value instanceof String)) {
            throw new IllegalArgumentException("请提交文本");
        }
        return (String) value;
    }

    /**
     * 排序值和开关必须为整数，避免小数被截断。
     *
     * @param value 排序值或开关
     * @return 校验后的整数
     */
    private Integer integer(Object value) {
        if (!(value instanceof Integer number)) {
            throw new IllegalArgumentException("请提交整数");
        }
        return number;
    }

    /**
     * 去除菜单名称首尾的空白。
     *
     * @param menuName 菜单名称
     */
    public void setMenuName(Object menuName) {
        this.menuName = menuName == null ? null : text(menuName).strip();
    }

    /**
     * 设置同级排序值。
     *
     * @param sortOrder 同级排序值
     */
    public void setSortOrder(Object sortOrder) {
        this.sortOrder = integer(sortOrder);
    }

    /**
     * 设置导航显示开关。
     *
     * @param isVisible 导航显示开关
     */
    public void setIsVisible(Object isVisible) {
        this.isVisible = integer(isVisible);
    }

    /**
     * 设置页面缓存开关。
     *
     * @param keepAlive 页面缓存开关
     */
    public void setKeepAlive(Object keepAlive) {
        this.keepAlive = integer(keepAlive);
    }

    /**
     * 设置菜单状态。
     *
     * @param status 菜单状态，0 停用、1 启用
     */
    public void setStatus(Object status) {
        this.status = integer(status);
    }

    /**
     * 拒绝提交菜单编码等未声明的字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("菜单表单不支持该字段");
    }
}
