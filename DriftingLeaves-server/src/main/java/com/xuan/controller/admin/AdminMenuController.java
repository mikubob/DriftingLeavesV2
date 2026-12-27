package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.system.MenuCreateDTO;
import com.xuan.dto.system.MenuOrderDTO;
import com.xuan.dto.system.MenuUpdateDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.system.IMenuService;
import com.xuan.vo.system.MenuNodeVO;
import com.xuan.vo.system.MenuVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.validator.constraints.UniqueElements;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端菜单树接口
 */
@Slf4j
@RestController
@RequestMapping("/admin/menus")
@RequiredArgsConstructor
public class AdminMenuController {

    private final IMenuService menuService;

    /**
     * 查询后台菜单树
     *
     * @param id 菜单 ID，省略时查询整棵树
     * @return 包含隐藏和停用菜单的节点列表
     */
    @GetMapping
    @SaCheckPermission("sys:menu:query")
    public Result<List<MenuNodeVO>> getMenuTree(
            @RequestParam(required = false) @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String id) {
        log.debug("查询后台菜单树，菜单 ID={}", id);
        return Result.ok(menuService.getMenuTree(id == null ? null : Long.valueOf(id)));
    }

    /**
     * 新增菜单
     *
     * @param createDTO 新增菜单参数
     * @return 新增的菜单
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("sys:menu:create")
    @OperationLog(value = OperationType.CREATE, target = "sys:menu", targetId = "#result.data.menuId",
            fields = {"menuCode", "parentId", "menuName", "menuType", "routeName", "path", "component",
                    "icon", "permissionId", "sortOrder", "isVisible", "keepAlive", "status"})
    public Result<MenuVO> addMenu(@Valid @RequestBody MenuCreateDTO createDTO) {
        MenuVO menu = menuService.addMenu(createDTO);
        log.info("新增菜单成功，菜单 ID={}", menu.getMenuId());
        return Result.ok(menu);
    }

    /**
     * 修改菜单资料及状态
     *
     * @param menuId 菜单 ID
     * @param updateDTO 菜单资料
     * @return 修改后的菜单
     */
    @PutMapping("/{menuId}")
    @SaCheckPermission("sys:menu:update")
    @OperationLog(value = OperationType.UPDATE, target = "sys:menu", targetId = "#menuId",
            fields = {"parentId", "menuName", "menuType", "routeName", "path", "component",
                    "icon", "permissionId", "sortOrder", "isVisible", "keepAlive", "status"})
    public Result<MenuVO> updateMenu(
            @PathVariable @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String menuId,
            @Valid @RequestBody MenuUpdateDTO updateDTO) {
        MenuVO menu = menuService.updateMenu(Long.valueOf(menuId), updateDTO);
        log.info("修改菜单成功，菜单 ID={}", menuId);
        return Result.ok(menu);
    }

    /**
     * 批量启停菜单
     *
     * @param statusDTO 菜单 ID 列表及目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("sys:menu:update")
    @OperationLog(value = OperationType.STATUS, target = "sys:menu", targetId = "#statusDTO.ids",
            fields = {"status"})
    public Result<Void> batchUpdateStatus(@Valid @RequestBody BinaryStatusDTO statusDTO) {
        menuService.batchUpdateStatus(statusDTO.getIds(), statusDTO.getStatus());
        log.info("批量修改菜单状态成功，数量={}，状态={}", statusDTO.getIds().size(), statusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 保存同级菜单的完整顺序
     *
     * @param orderDTO 父节点和按目标顺序排列的同级菜单 ID
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("sys:menu:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "sys:menu", targetId = "#orderDTO.ids",
            fields = {"parentId"})
    public Result<Void> batchUpdateSortOrder(@Valid @RequestBody MenuOrderDTO orderDTO) {
        menuService.batchUpdateSortOrder(orderDTO.getParentId(), orderDTO.getIds());
        log.info("保存同级菜单排序成功，父节点 ID={}，数量={}", orderDTO.getParentId(), orderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 删除一个或多个叶子菜单
     *
     * @param ids 以逗号分隔的菜单 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("sys:menu:delete")
    @OperationLog(value = OperationType.DELETE, target = "sys:menu", targetId = "#ids")
    public Result<Void> batchDeleteMenus(
            @RequestParam @Size(min = 1, max = 100) @UniqueElements
            List<@Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE) String> ids) {
        menuService.batchDeleteMenus(ids.stream().map(Long::valueOf).toList());
        log.info("删除菜单成功，数量={}", ids.size());
        return Result.ok(null);
    }
}
