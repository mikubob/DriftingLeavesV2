package com.xuan.service.auth;

import com.xuan.dto.PasswordSetDTO;
import com.xuan.dto.ProfilePatchDTO;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.vo.auth.AccountVO;
import com.xuan.vo.auth.BindingVO;
import com.xuan.vo.auth.UserVO;

import java.util.List;

/**
 * 本人账号服务接口。
 */
public interface IAccountService {

    /**
     * 读取当前会话的账号资料和授权。
     *
     * @return 当前账号信息
     */
    AccountVO getCurrentAccount();

    /**
     * 按当前入口组装账号信息。
     *
     * @param userId 已认证的用户 ID
     * @param blog 是否从博客登录
     * @return 本人资料、有效角色、权限范围和菜单
     */
    AccountVO getAccount(long userId, boolean blog);

    /**
     * 只允许修改当前账号，首次补绑和换绑均需本人验证码。
     *
     * @param profilePatchDTO 本次提交的资料
     * @return 保存后的本人资料
     */
    UserVO updateProfile(ProfilePatchDTO profilePatchDTO);

    /**
     * 向未占用的新地址发送本人换绑码。
     *
     * @param email 归一化的新邮箱
     */
    void sendProfileEmailCode(String email);

    /**
     * 近期认证后修改密码，首次设置只接受平台登录。
     *
     * @param passwordSetDTO 原密码及新密码
     */
    void setPassword(PasswordSetDTO passwordSetDTO);

    /**
     * 验证原密码并保留至少一个可用平台。
     *
     * @param currentPassword 当前密码
     */
    void clearPassword(String currentPassword);

    /**
     * 向目标账号的新邮箱发送后台换绑码。
     *
     * @param userId 目标账号 ID
     * @param email 归一化的新邮箱
     */
    void sendAdminEmailCode(long userId, String email);

    /**
     * 核对后台换绑码，在账号写事务内更换邮箱并终止旧订阅。
     *
     * @param user 修改前的目标账号
     * @param email 归一化的新邮箱
     * @param code 后台换绑码
     */
    void changeAdminEmail(SysUser user, String email, String code);

    /**
     * 按平台和稳定标识定位唯一绑定。
     *
     * @param source 平台编码
     * @param uuid 已验证的平台用户标识
     * @return 当前绑定，未绑定时为空
     */
    SysUserOAuth findIdentity(String source, String uuid);

    /**
     * 只读取当前账号对外展示的绑定字段。
     *
     * @return 按平台排序的绑定摘要
     */
    List<BindingVO> listBindings();

    /**
     * 已验证原会话后才写入，同一身份重复提交保留原绑定时间。
     *
     * @param userId 发起绑定的账号 ID
     * @param source 平台编码
     * @param uuid 平台用户标识
     * @return 新建或已存在的绑定摘要
     */
    BindingVO bindPlatform(long userId, String source, String uuid);

    /**
     * 近期认证后按原绑定主键解除本人绑定，保留至少一种登录方式。
     *
     * @param source 待解除的平台
     */
    void unbindPlatform(String source);

    /**
     * 按当前令牌的签发时间检查最近五分钟内是否完成认证。
     *
     * @return 由第三方平台认证时为 true，认证过期时要求重新登录
     */
    boolean checkRecentLogin();
}
