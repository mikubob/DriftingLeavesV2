package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.entity.site.BlogSiteConfig;
import com.xuan.entity.site.HomeSocialLink;
import com.xuan.entity.site.SiteOwnerProfile;
import com.xuan.mapper.site.ConfigMapper;
import com.xuan.mapper.site.OwnerProfileMapper;
import com.xuan.mapper.site.SocialMapper;
import com.xuan.service.site.ISiteService;
import com.xuan.vo.site.ProfileVO;
import com.xuan.vo.site.PublicSocialVO;
import com.xuan.vo.site.SiteVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * 三站公共资料服务实现类。
 */
@Service
@RequiredArgsConstructor
public class SiteServiceImpl extends ServiceImpl<ConfigMapper, BlogSiteConfig> implements ISiteService {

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
            BlogSiteConfig config = lambdaQuery()
                    .select(BlogSiteConfig::getConfigValue)
                    .eq(BlogSiteConfig::getConfigKey, "site")
                    .eq(BlogSiteConfig::getIsPublic, 1)
                    .one();
            if (config != null) {
                site = jsonMapper.readValue(config.getConfigValue(), SiteVO.Settings.class);
            }
        }

        // 2. 站长名片独立于登录账号，不读取用户表。
        SiteOwnerProfile owner = ownerProfileMapper.selectOne(new LambdaQueryWrapper<SiteOwnerProfile>()
                .select(SiteOwnerProfile::getNickname, SiteOwnerProfile::getTagline, SiteOwnerProfile::getDescription,
                        SiteOwnerProfile::getAvatar, SiteOwnerProfile::getWebsite, SiteOwnerProfile::getPublicEmail,
                        SiteOwnerProfile::getGithubUrl, SiteOwnerProfile::getLocation)
                .eq(SiteOwnerProfile::getProfileId, 1L));
        ProfileVO profile = owner == null ? null : BeanUtil.copyProperties(owner, ProfileVO.class);

        // 3. 只展示启用的链接，排序值相同时按 ID 排列。
        List<HomeSocialLink> links = socialMapper.selectList(new LambdaQueryWrapper<HomeSocialLink>()
                .select(HomeSocialLink::getSocialId, HomeSocialLink::getName, HomeSocialLink::getIcon,
                        HomeSocialLink::getUrl, HomeSocialLink::getSortOrder)
                .eq(HomeSocialLink::getStatus, 1)
                .orderByAsc(HomeSocialLink::getSortOrder, HomeSocialLink::getSocialId));
        return new SiteVO(site, profile, BeanUtil.copyToList(links, PublicSocialVO.class));
    }
}
