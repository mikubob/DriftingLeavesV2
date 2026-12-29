package com.xuan.service.site;

import com.xuan.dto.ConfigDTO;
import com.xuan.dto.OwnerProfileDTO;
import com.xuan.vo.site.AdminProfileVO;
import com.xuan.vo.site.ConfigVO;
import com.xuan.vo.site.SiteVO;

import java.util.List;

/**
 * 查询三站公开资料，维护站长名片、站点设置和互动策略。
 */
public interface ISiteService {

    /**
     * 查询当前站点可展示的公共资料。
     *
     * @param siteCode 已核验的站点编码
     * @return 公开设置、站长名片和社交链接
     */
    SiteVO getSite(String siteCode);

    /**
     * 读取站长名片。
     *
     * @return 公开资料和维护时间，未设置时为 null
     */
    AdminProfileVO getOwnerProfile();

    /**
     * 保存站长名片，公开邮箱与登录账号独立。
     *
     * @param ownerProfileDTO 三站共用的名片资料
     * @return 保存后的名片
     */
    AdminProfileVO saveOwnerProfile(OwnerProfileDTO ownerProfileDTO);

    /**
     * 查询站点及互动配置。
     *
     * @param configKey 指定配置键，不传时查询全部三种配置
     * @return 匹配的配置列表
     */
    List<ConfigVO> listSiteConfigs(String configKey);

    /**
     * 保存指定配置，不改变已有审核结果。
     *
     * @param configKey 要保存的配置键
     * @param configDTO 内容、说明和公开标记
     * @return 保存后的配置
     */
    ConfigVO updateSiteConfig(String configKey, ConfigDTO configDTO);
}
