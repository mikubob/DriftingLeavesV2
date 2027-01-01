package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.admin.MenuRouteVO;
import xyz.xuan.server.service.MenuService;

import java.util.List;

/**
 * 后台路由菜单接口
 */
@RestController
@RequestMapping("/admin/routes")
@RequiredArgsConstructor
public class MenuRouteController {

    private final MenuService menuService;

    /**
     * 获取当前登录用户的后台路由
     *
     * @return 按同级显示顺序排列的菜单树
     */
    @GetMapping
    public ResponseResult<List<MenuRouteVO>> getCurrentUserRouteTree() {
        Long userId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return ResponseResult.ok(menuService.getRouteTreeByUserId(userId));
    }
}
