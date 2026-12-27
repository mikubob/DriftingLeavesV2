package com.xuan.service.auth;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.system.SysUser;
import com.xuan.vo.auth.AccountVO;

/**
 * 本人账号服务接口。
 */
public interface IAccountService extends IService<SysUser> {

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

    /**
     * 向目标账号的新邮箱发送后台换绑码。
     *
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     */
    void adminEmailCode(long userId, String email);

    /**
     * 核对后台换绑码，在账号写事务内更换邮箱并终止旧订阅。
     *
     * @param user 已锁定的目标账号
     * @param email 归一化的新邮箱
     * @param code 后台换绑码
     */
    void changeAdminEmail(SysUser user, String email, String code);
}
