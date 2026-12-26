package com.xuan.service.auth;

import com.xuan.vo.auth.AccountVO;

/**
 * 本人账号服务接口。
 */
public interface IAccountService {

    /**
     * 读取当前会话的账号资料和授权。
     *
     * @return 当前账号信息
     */
    AccountVO current();

    /**
     * 按当前入口组装账号信息。
     *
     * @param userId 已认证的用户 ID
     * @param blog 是否从博客登录
     * @return 本人资料、有效角色、权限范围和菜单
     */
    AccountVO account(long userId, boolean blog);
}
