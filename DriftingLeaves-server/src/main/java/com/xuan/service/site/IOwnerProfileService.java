package com.xuan.service.site;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.dto.site.OwnerProfileDTO;
import com.xuan.entity.site.SiteOwnerProfile;
import com.xuan.vo.site.AdminProfileVO;

/**
 * 站长名片服务接口。
 */
public interface IOwnerProfileService extends IService<SiteOwnerProfile> {

    /**
     * 读取站长名片。
     *
     * @return 公开资料和维护时间，未设置时为 null
     */
    AdminProfileVO detail();

    /**
     * 保存站长名片，公开邮箱与登录账号独立。
     *
     * @param form 三站共用的名片资料
     * @return 保存后的名片
     */
    AdminProfileVO save(OwnerProfileDTO form);
}
