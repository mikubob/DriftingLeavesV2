package com.xuan.vo.auth;

import com.xuan.vo.system.MenuNodeVO;
import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * <p>
 * 账号授权视图类 - 登录和恢复身份时返回本人资料及当前入口的有效授权。
 * </p>
 */
@Data
@Builder
public class AccountVO {

    /**
     * 本人资料
     */
    private UserVO user;

    /**
     * 已启用的角色码
     */
    private List<String> roleCodes;

    /**
     * 有效操作权限码
     */
    private List<String> permissionCodes;

    /**
     * 按权限码合并后的 SELF 或 ALL 数据范围
     */
    private Map<String, String> dataScopes;

    /**
     * 当前入口的授权菜单树，博客返回空数组
     */
    private List<MenuNodeVO> menus;
}
