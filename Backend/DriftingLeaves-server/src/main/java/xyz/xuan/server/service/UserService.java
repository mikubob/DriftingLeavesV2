package xyz.xuan.server.service;

import cn.dev33.satoken.stp.StpLogic;
import com.baomidou.mybatisplus.spring.service.IService;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.PasswordLoginDTO;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.vo.LoginTokenVO;
import xyz.xuan.pojo.vo.UserAvatarVO;
import xyz.xuan.pojo.vo.UserProfileVO;

/**
 * 用户服务
 */
public interface UserService extends IService<User> {

    /**
     * 使用本站密码登录博客或后台
     *
     * @param passwordLoginDTO 登录账号和密码
     * @param stpLogic         当前端的会话管理对象
     * @return 登录令牌及剩余有效时间
     * @throws BusinessException 账号或密码错误、账号停用或无后台访问权限
     */
    LoginTokenVO loginWithPassword(PasswordLoginDTO passwordLoginDTO, StpLogic stpLogic);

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
}
