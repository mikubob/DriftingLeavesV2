package com.xuan.service.auth;

import com.xuan.entity.system.SysUserOAuth;
import com.xuan.vo.auth.BindingVO;

import java.util.List;

/**
 * 管理已核验的第三方身份，绑定和解绑各自使用独立的业务事务。
 */
public interface IOAuthBindingService {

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
     * @param userId 当前账号 ID
     * @return 按平台排序的绑定摘要
     */
    List<BindingVO> listBindings(long userId);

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
     * 按原绑定主键删除，不能移除同平台后来换绑的新身份。
     *
     * @param userId 本人账号 ID
     * @param source 待解除的平台
     */
    void unbindPlatform(long userId, String source);
}
