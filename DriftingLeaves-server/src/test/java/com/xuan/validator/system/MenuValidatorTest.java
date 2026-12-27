package com.xuan.validator.system;

import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.entity.system.SysMenu;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * 验证菜单维护和角色授权共用的层级规则。
 */
class MenuValidatorTest {

    private final MenuValidator menuValidator = new MenuValidator();

    /**
     * 目录可以嵌套或挂页面，按钮只能挂在页面下，未知类型不能加入菜单树。
     */
    @Test
    void checksParentAndChildTypes() {
        assertThat(menuValidator.canContain("D", "D")).isTrue();
        assertThat(menuValidator.canContain("D", "M")).isTrue();
        assertThat(menuValidator.canContain("M", "B")).isTrue();
        assertThat(menuValidator.canContain("D", "B")).isFalse();
        assertThat(menuValidator.canContain("M", "M")).isFalse();
        assertThat(menuValidator.canContain("B", "B")).isFalse();
        assertThat(menuValidator.canContain("D", "X")).isFalse();
    }

    /**
     * 新增菜单时上级链已经存在循环，即使还没有新菜单 ID 也要拒绝。
     */
    @Test
    void rejectsCycleAboveNewMenu() {
        Map<Long, SysMenu> menus = Map.of(
                1L, SysMenu.builder().menuId(1L).menuType("D").parentId(2L).build(),
                2L, SysMenu.builder().menuId(2L).menuType("D").parentId(1L).build());
        MenuUpdateDTO form = new MenuUpdateDTO("1", "Notes", "/notes", "Layout", null, null);
        form.setMenuType("D");

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> menuValidator.checkStructure(null, form, menus))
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

        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> menuValidator.checkStructure(1L, form, Map.of(2L, child)))
                .satisfies(error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }
}
