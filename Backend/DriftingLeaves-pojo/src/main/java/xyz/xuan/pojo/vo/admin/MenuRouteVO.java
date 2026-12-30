package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.List;

/**
 * 后台路由和管理菜单树节点
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MenuRouteVO extends MenuVO {

    // 子菜单，叶子节点返回空数组
    private List<MenuRouteVO> children = new ArrayList<>();
}
