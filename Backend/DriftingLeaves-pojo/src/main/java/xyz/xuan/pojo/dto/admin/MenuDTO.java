package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * 新增或编辑后台菜单
 */
@Data
public class MenuDTO {

    // 菜单标题
    @NotBlank
    @Size(max = 50)
    private String title;

    // 菜单图标
    @Size(max = 50)
    private String icon;

    // 前端路由路径
    @NotBlank
    @Size(max = 255)
    private String path;

    // 页面组件，目录用 RouteView，内嵌页用 Iframe
    @Size(max = 255)
    private String component;

    // 重定向路径
    @Size(max = 255)
    private String redirect;

    // 固定页签，1 是，0 否
    @NotNull
    @Min(0)
    @Max(1)
    private Integer affix;

    // 父菜单 ID，顶层为空
    @Positive
    private Long parentId;

    // 路由名称
    @Size(max = 255)
    private String name;

    // 隐藏导航项，1 是，0 否
    @NotNull
    @Min(0)
    @Max(1)
    private Integer hideInMenu;

    // 内嵌页或外链地址
    @Size(max = 255)
    private String url;

    // 隐藏面包屑，1 是，0 否
    @NotNull
    @Min(0)
    @Max(1)
    private Integer hideInBreadcrumb;

    // 隐藏子菜单，1 是，0 否
    @NotNull
    @Min(0)
    @Max(1)
    private Integer hideChildrenInMenu;

    // 缓存页面，1 是，0 否
    @NotNull
    @Min(0)
    @Max(1)
    private Integer keepAlive;

    // 外链打开方式，非外链菜单为空
    @Pattern(regexp = "_blank|_self|_parent")
    private String target;

    // 同级显示顺序，数值越小越靠前
    @NotNull
    private Integer orderNum;

    /**
     * 校验内嵌页和外链的地址及打开方式
     *
     * @return 地址和打开方式是否符合菜单类型要求
     */
    @AssertTrue
    public boolean isLinkValid() {
        boolean iframe = "Iframe".equals(component);
        if (url == null) {
            return !iframe && target == null;
        }
        boolean requiresTarget = !iframe;
        boolean hasTarget = target != null;
        if (hasTarget != requiresTarget) {
            return false;
        }

        try {
            URI address = new URI(url);
            if (address.getHost() == null || address.getPort() > 65535) {
                return false;
            }
            String scheme = address.getScheme();
            return StrUtil.equalsAnyIgnoreCase(scheme, "http", "https");
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
