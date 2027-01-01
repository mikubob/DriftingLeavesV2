package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.pojo.dto.blog.UserOauthCallbackDTO;
import xyz.xuan.pojo.entity.UserOauth;
import xyz.xuan.pojo.enums.OauthAction;
import xyz.xuan.pojo.enums.OauthSource;
import xyz.xuan.pojo.vo.UserOauthAuthorizeVO;
import xyz.xuan.pojo.vo.UserOauthCallbackVO;

import java.util.List;

/**
 * 第三方账号绑定服务
 */
public interface UserOauthService extends IService<UserOauth> {

    /**
     * 查询已启用的第三方平台
     *
     * @return 平台标识列表
     */
    List<OauthSource> getEnabledSources();

    /**
     * 生成一次性授权状态及跳转地址
     *
     * @param source 平台标识
     * @param action 授权用途
     * @return 平台授权地址
     */
    UserOauthAuthorizeVO authorize(OauthSource source, OauthAction action);

    /**
     * 核验授权票据，按发起时的用途登录或绑定
     *
     * @param source               平台标识
     * @param userOauthCallbackDTO 授权码和状态值
     * @return 登录或绑定结果
     */
    UserOauthCallbackVO completeAuthorization(OauthSource source, UserOauthCallbackDTO userOauthCallbackDTO);
}
