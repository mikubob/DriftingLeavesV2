package com.xuan.service.system.impl;

import com.xuan.dto.MenuCreateDTO;
import com.xuan.dto.MenuUpdateDTO;
import com.xuan.entity.system.SysMenu;
import com.xuan.mapper.system.MenuMapper;
import com.xuan.mapper.system.PermissionMapper;
import com.xuan.mapper.system.RoleMenuMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证菜单维护和角色授权共用的层级规则。
 */
class MenuServiceImplTest {

    private final MenuMapper menus = mock(MenuMapper.class);
    private final PermissionMapper permissions = mock(PermissionMapper.class);
    private final MenuServiceImpl service = new MenuServiceImpl(menus, permissions, mock(RoleMenuMapper.class));

    /**
     * 目录可以嵌套或挂页面，按钮只能挂在页面下，未知类型不能加入菜单树。
     */
    @Test
    void checksParentAndChildTypes() {
        assertThat(SysMenu.canContain("D", "D")).isTrue();
        assertThat(SysMenu.canContain("D", "M")).isTrue();
        assertThat(SysMenu.canContain("M", "B")).isTrue();
        assertThat(SysMenu.canContain("D", "B")).isFalse();
        assertThat(SysMenu.canContain("M", "M")).isFalse();
        assertThat(SysMenu.canContain("B", "B")).isFalse();
        assertThat(SysMenu.canContain("D", "X")).isFalse();
    }

    /**
     * 新增菜单时上级链已经存在循环，即使还没有新菜单 ID 也要拒绝。
     */
    @Test
    void rejectsCycleAboveNewMenu() {
        when(menus.selectMenuStructure()).thenReturn(Map.of(
                1L, SysMenu.builder().menuId(1L).menuType("D").parentId(2L).build(),
                2L, SysMenu.builder().menuId(2L).menuType("D").parentId(1L).build()));
        MenuCreateDTO form = new MenuCreateDTO("1", "Notes", "/notes", "Layout", null, null);
        form.setMenuType("D");
        form.setKeepAlive(0);

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.addMenu(form))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    /**
     * 停用且隐藏的页面也要保留合法上级，不能把所属目录改为页面。
     */
    @Test
    void checksHiddenChildrenBeforeTypeChange() {
        SysMenu child = SysMenu.builder().menuId(2L).parentId(1L).menuType("M").isVisible(0).status(0).build();
        MenuUpdateDTO form = new MenuUpdateDTO(null, "Tags", "/tags", "content/tag/index", null, "3");
        form.setMenuType("M");
        when(permissions.exists(any())).thenReturn(true);
        when(menus.selectMenuStructure()).thenReturn(Map.of(
                1L, SysMenu.builder().menuId(1L).menuType("D").build(), 2L, child));

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.updateMenu(1L, form))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }
}
