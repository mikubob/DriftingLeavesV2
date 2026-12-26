package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 新增或修改后返回的菜单资料。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuVO {

    /** 菜单 ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long menuId;

    /** 父节点 ID，根节点为空。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long parentId;

    /** 菜单编码。 */
    private String menuCode;

    /** 菜单名称。 */
    private String menuName;

    /** 节点类型，D 目录、M 页面、B 按钮。 */
    private String menuType;

    /** 前端路由名。 */
    private String routeName;

    /** 路由路径。 */
    private String path;

    /** 前端组件注册键。 */
    private String component;

    /** 图标标识。 */
    private String icon;

    /** 关联权限 ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long permissionId;

    /** 同级展示顺序。 */
    private Integer sortOrder;

    /** 是否在导航显示。 */
    private Integer isVisible;

    /** 是否缓存页面。 */
    private Integer keepAlive;

    /** 启用状态。 */
    private Integer status;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    private LocalDateTime createTime;

    /** 更新时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
    private LocalDateTime updateTime;
}
