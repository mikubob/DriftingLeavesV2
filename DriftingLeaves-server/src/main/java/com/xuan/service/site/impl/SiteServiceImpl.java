package com.xuan.service.site.impl;

import com.xuan.mapper.ConfigMapper;
import com.xuan.mapper.OwnerProfileMapper;
import com.xuan.mapper.SocialMapper;
import com.xuan.service.site.ISiteService;
import com.xuan.vo.site.SiteVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * 三站公共资料服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SiteServiceImpl implements ISiteService {

    private final ConfigMapper configMapper;
    private final OwnerProfileMapper ownerProfileMapper;
    private final SocialMapper socialMapper;
    private final JsonMapper jsonMapper;

    /**
     * 查询当前站点可展示的公共资料。
     *
     * @param siteCode 已核验的站点编码
     * @return 公开设置、站长名片和社交链接
     */
    @Override
    public SiteVO detail(String siteCode) {
        // 1. 简历站不读取站点配置，其他站点只映射允许公开的字段。
        SiteVO.Settings site = null;
        if ("home".equals(siteCode) || "blog".equals(siteCode)) {
            String value = configMapper.selectPublicSite();
            if (value != null) {
                site = jsonMapper.readValue(value, SiteVO.Settings.class);
            }
        }

        // 2. 站长名片独立于登录账号，不读取用户表。
        return new SiteVO(site, ownerProfileMapper.selectPublicProfile(), socialMapper.listPublicSocials());
    }
}
