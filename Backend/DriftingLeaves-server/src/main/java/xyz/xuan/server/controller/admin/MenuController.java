package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.MenuDTO;
import xyz.xuan.pojo.dto.admin.MenuQueryDTO;
import xyz.xuan.pojo.dto.admin.MenuStatusDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;
import xyz.xuan.pojo.vo.admin.MenuVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.MenuService;

import java.util.List;

/**
 * 后台菜单管理接口
 */
@RestController
@RequestMapping("/admin/menus")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;

    /**
     * 查询或搜索管理菜单树
     *
     * @param menuQueryDTO 菜单筛选条件
     * @return 包含上级目录的菜单树
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:list")
    public ResponseResult<List<MenuRouteVO>> getMenuTree(@Valid MenuQueryDTO menuQueryDTO) {
        return ResponseResult.ok(menuService.getMenuTree(menuQueryDTO));
    }

    /**
     * 查询菜单详情
     *
     * @param id 菜单 ID
     * @return 菜单详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:details")
    public ResponseResult<MenuVO> getMenuDetail(@PathVariable @Positive Long id) {
        MenuVO menu = menuService.getMenuDetail(id);
        return ResponseResult.ok(menu);
    }

    /**
     * 新增菜单
     *
     * @param menuDTO 菜单资料
     * @return 新增菜单的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:add")
    @LogOperation(action = OperationType.ADD, targetType = "菜单")
    public ResponseResult<Long> addMenu(@Valid @RequestBody MenuDTO menuDTO) {
        Long menuId = menuService.addMenu(menuDTO);
        return ResponseResult.ok(menuId);
    }

    /**
     * 编辑菜单资料
     *
     * @param id      菜单 ID
     * @param menuDTO 菜单资料
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "菜单")
    public ResponseResult<Void> updateMenu(@PathVariable @Positive Long id,
                                           @Valid @RequestBody MenuDTO menuDTO) {
        menuService.updateMenu(id, menuDTO);
        return ResponseResult.ok();
    }

    /**
     * 启用或停用菜单
     *
     * @param id            菜单 ID
     * @param menuStatusDTO 启停参数
     * @return 启停结果
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:status:update")
    @LogOperation(action = OperationType.STATUS, targetType = "菜单")
    public ResponseResult<Void> updateMenuStatus(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody MenuStatusDTO menuStatusDTO) {
        menuService.updateMenuStatus(id, menuStatusDTO.getIsDisable());
        return ResponseResult.ok();
    }

    /**
     * 删除菜单
     *
     * @param id 菜单 ID
     * @return 删除结果
     */
    @DeleteMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:menu:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "菜单")
    public ResponseResult<Void> deleteMenu(@PathVariable @Positive Long id) {
        menuService.deleteMenu(id);
        return ResponseResult.ok();
    }
}
