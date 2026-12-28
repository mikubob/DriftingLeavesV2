package com.xuan.vo.system;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.ArrayList;
import java.util.List;

/**
 * 展示目录、页面或按钮及其直接子节点。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MenuNodeVO extends MenuVO {

    /**
     * 访问页面或使用按钮需要的权限码
     */
    private String permissionCode;

    /**
     * 当前树中的直接子节点
     */
    private List<MenuNodeVO> children = new ArrayList<>();
}
