package xyz.xuan.server.service;

import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.dto.admin.UserCreateDTO;
import xyz.xuan.pojo.dto.admin.UserDTO;
import xyz.xuan.pojo.dto.admin.UserQueryDTO;
import xyz.xuan.pojo.dto.blog.EmailVerificationDTO;
import xyz.xuan.pojo.dto.blog.ResetPasswordDTO;
import xyz.xuan.pojo.dto.blog.UserProfileDTO;
import xyz.xuan.pojo.dto.blog.UserRegisterDTO;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;
import xyz.xuan.pojo.vo.admin.UserDetailVO;
import xyz.xuan.pojo.vo.admin.UserVO;

import java.util.List;

/**
 * 用户服务
 */
public interface UserService extends IService<User> {

    /**
     * 使用本站密码登录博客或后台
     *
     * @param passwordLoginDTO 登录账号和密码
     * @param loginEntry       登录入口
     * @return 登录令牌及剩余有效时间
     * @throws BusinessException 账号或密码错误、账号停用或无后台访问权限
     */
    LoginTokenVO loginWithPassword(PasswordLoginDTO passwordLoginDTO, LoginEntryEnum loginEntry);

    /**
     * 查询当前登录用户的信息
     *
     * @param stpLogic 当前端的会话管理对象
     * @return 用户资料、已绑定平台、角色和权限
     * @throws BusinessException 用户不存在或账号已停用
     */
    UserProfileVO getCurrentUserProfile(StpLogic stpLogic);

    /**
     * 更换当前博客用户的头像
     *
     * @param file 头像图片
     * @return 新头像签名地址
     * @throws BusinessException 图片无效、上传失败或登录失效
     */
    UserAvatarVO updateCurrentUserAvatar(MultipartFile file);

    /**
     * 验证邮箱并创建普通用户
     *
     * @param userRegisterDTO 博客注册资料
     * @return 新用户 ID
     * @throws BusinessException 邮箱验证码无效或普通用户角色不可用
     */
    Long registerUser(UserRegisterDTO userRegisterDTO);

    /**
     * 通过已验证邮箱重置密码
     *
     * @param resetPasswordDTO 邮箱、验证码和新密码
     * @throws BusinessException 邮箱或验证码无效
     */
    void resetPassword(ResetPasswordDTO resetPasswordDTO);

    /**
     * 修改当前用户的公开资料
     *
     * @param userProfileDTO 昵称和简介
     * @throws BusinessException 账号已失效
     */
    void updateCurrentUserProfile(UserProfileDTO userProfileDTO);

    /**
     * 验证并保存当前用户的邮箱
     *
     * @param emailVerificationDTO 目标邮箱和验证码
     * @throws BusinessException 身份未确认、账号失效或验证码错误
     */
    void updateCurrentUserEmail(EmailVerificationDTO emailVerificationDTO);

    /**
     * 设置或修改当前用户的密码
     *
     * @param newPassword 本站新密码
     * @throws BusinessException 身份未确认或账号失效
     */
    void updateCurrentUserPassword(String newPassword);

    /**
     * 获取已确认身份的博客用户
     *
     * @return 本人用户 ID
     */
    Long getConfirmedUserId();

    /**
     * 使用平台身份登录博客，未绑定时注册普通账号
     *
     * @param userOauth     平台身份及已有绑定
     * @param username      平台用户名
     * @param currentUserId 确认身份时的原用户 ID，普通登录为空
     * @return 博客令牌
     */
    LoginTokenVO loginWithOauth(UserOauth userOauth, String username, Long currentUserId);

    /**
     * 将平台身份绑定到已确认的本人账号
     *
     * @param userOauth 平台及账号标识
     */
    void bindUserOauth(UserOauth userOauth);

    /**
     * 解除本人指定平台的绑定
     *
     * @param source 平台标识
     */
    void unbindUserOauth(OauthSource source);

    /**
     * 清除本站密码并注销全部会话
     */
    void clearCurrentUserPassword();

    /**
     * 查询或搜索用户
     *
     * @param userQueryDTO 分页和筛选条件
     * @return 用户分页结果
     */
    PageResult<UserVO> getUserPage(UserQueryDTO userQueryDTO);

    /**
     * 查询用户资料和已分配的角色
     *
     * @param userId 用户 ID
     * @return 用户详情
     * @throws BusinessException 用户不存在
     */
    UserDetailVO getUserDetail(Long userId);

    /**
     * 创建启用且尚未分配角色的账号
     *
     * @param userCreateDTO 用户资料和初始密码
     * @return 用户 ID
     * @throws BusinessException 指定头像未登记
     */
    Long addUser(UserCreateDTO userCreateDTO);

    /**
     * 编辑用户资料，保留登录凭据和授权
     *
     * @param userId  用户 ID
     * @param userDTO 用户资料
     * @throws BusinessException 用户或新头像不存在
     */
    void updateUser(Long userId, UserDTO userDTO);

    /**
     * 启用或停用用户
     *
     * @param userId 用户 ID
     * @param status 1 启用，0 禁用
     * @throws BusinessException 用户不存在
     */
    void updateUserStatus(Long userId, Integer status);

    /**
     * 批量删除用户并清理关联数据
     *
     * @param userIds 待删除的用户 ID 列表
     * @throws BusinessException 待删除的用户仍有文章、评论或留言
     */
    void deleteUsers(List<Long> userIds);
}
