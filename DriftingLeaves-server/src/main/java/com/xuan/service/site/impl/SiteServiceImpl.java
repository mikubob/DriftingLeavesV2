package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.config.ApiTimeFormats;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.ConfigDTO;
import com.xuan.dto.OwnerProfileDTO;
import com.xuan.entity.site.BlogSiteConfig;
import com.xuan.entity.site.HomeSocialLink;
import com.xuan.entity.site.SiteOwnerProfile;
import com.xuan.mapper.site.ConfigMapper;
import com.xuan.mapper.site.OwnerProfileMapper;
import com.xuan.mapper.site.SocialMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.ISiteService;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.site.AdminProfileVO;
import com.xuan.vo.site.ConfigVO;
import com.xuan.vo.site.ProfileVO;
import com.xuan.vo.site.PublicSocialVO;
import com.xuan.vo.site.SiteVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 查询三站公开资料，维护站长名片、站点设置和互动策略。
 */
@Service
@RequiredArgsConstructor
public class SiteServiceImpl implements ISiteService {

    private static final long PROFILE_ID = 1L;
    private static final List<String> KEYS = List.of("site", "comment", "message");
    private static final Set<String> SITE_FIELDS = Set.of(
            "title", "description", "icp", "publicSecurityRecord", "startDate");
    private static final Set<String> POLICY_FIELDS = Set.of("enabled", "reviewRequired");
    private static final int MAX_CONFIG_BYTES = 16 * 1024;

    private final ConfigMapper configMapper;
    private final OwnerProfileMapper ownerProfileMapper;
    private final SocialMapper socialMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;
    private final JsonMapper jsonMapper;
    private final ApiTimeFormats apiTimeFormats;

    @Override
    public SiteVO getSite(String siteCode) {
        // 1. 简历站不读取站点配置，其他站点只映射允许公开的字段。
        SiteVO.Settings site = null;
        if ("home".equals(siteCode) || "blog".equals(siteCode)) {
            BlogSiteConfig config = configMapper.selectOne(new LambdaQueryWrapper<BlogSiteConfig>()
                    .select(BlogSiteConfig::getConfigValue)
                    .eq(BlogSiteConfig::getConfigKey, "site")
                    .eq(BlogSiteConfig::getIsPublic, 1));
            if (config != null) {
                Map<String, Object> settings = readConfigValue(config.getConfigValue());
                site = jsonMapper.convertValue(settings, SiteVO.Settings.class);
            }
        }

        // 2. 站长名片独立于登录账号，不读取用户表。
        SiteOwnerProfile owner = ownerProfileMapper.selectOne(new LambdaQueryWrapper<SiteOwnerProfile>()
                .select(SiteOwnerProfile::getNickname, SiteOwnerProfile::getTagline, SiteOwnerProfile::getDescription,
                        SiteOwnerProfile::getAvatar, SiteOwnerProfile::getWebsite, SiteOwnerProfile::getPublicEmail,
                        SiteOwnerProfile::getGithubUrl, SiteOwnerProfile::getLocation)
                .eq(SiteOwnerProfile::getProfileId, PROFILE_ID));
        ProfileVO profile = owner == null ? null : BeanUtil.copyProperties(owner, ProfileVO.class);

        // 3. 只展示启用的链接，排序值相同时按 ID 排列。
        List<HomeSocialLink> links = socialMapper.selectList(new LambdaQueryWrapper<HomeSocialLink>()
                .select(HomeSocialLink::getSocialId, HomeSocialLink::getName, HomeSocialLink::getIcon,
                        HomeSocialLink::getUrl, HomeSocialLink::getSortOrder)
                .eq(HomeSocialLink::getStatus, 1)
                .orderByAsc(HomeSocialLink::getSortOrder, HomeSocialLink::getSocialId));
        return new SiteVO(site, profile, BeanUtil.copyToList(links, PublicSocialVO.class));
    }

    @Override
    public AdminProfileVO getOwnerProfile() {
        saTokenAuthorization.requireAdminAll("site:ownerProfile:query");
        SiteOwnerProfile profile = ownerProfileMapper.selectById(PROFILE_ID);
        return profile == null ? null : BeanUtil.copyProperties(profile, AdminProfileVO.class);
    }

    @Override
    @Transactional
    public AdminProfileVO saveOwnerProfile(OwnerProfileDTO ownerProfileDTO) {
        // 1. 核对管理权限，再按当前文件范围检查头像。
        saTokenAuthorization.requireAdminAll("site:ownerProfile:update");
        fileService.checkPublicImage(ownerProfileDTO.getAvatar());
        if ((ownerProfileDTO.getWebsite() != null && !UrlUtil.isWebUrl(URI.create(ownerProfileDTO.getWebsite())))
                || (ownerProfileDTO.getGithubUrl() != null && !UrlUtil.isWebUrl(URI.create(ownerProfileDTO.getGithubUrl())))) {
            throw new IllegalArgumentException("请填写有效的个人网站或 GitHub 主页地址");
        }

        // 2. 只维护单站记录，公开邮箱不触发账号换绑或会话注销。
        SiteOwnerProfile profile = BeanUtil.copyProperties(ownerProfileDTO, SiteOwnerProfile.class);
        profile.setProfileId(PROFILE_ID);
        ownerProfileMapper.insertOrUpdate(profile);
        return BeanUtil.copyProperties(ownerProfileMapper.selectById(PROFILE_ID), AdminProfileVO.class);
    }

    @Override
    public List<ConfigVO> listSiteConfigs(String configKey) {
        if (configKey != null && !KEYS.contains(configKey)) {
            throw new IllegalArgumentException("不支持该配置键");
        }
        return configMapper.selectList(new LambdaQueryWrapper<BlogSiteConfig>()
                        .in(BlogSiteConfig::getConfigKey, configKey == null ? KEYS : List.of(configKey))
                        .orderByAsc(BlogSiteConfig::getConfigKey))
                .stream()
                .map(this::toConfig)
                .toList();
    }

    @Override
    @Transactional
    public ConfigVO updateSiteConfig(String configKey, ConfigDTO configDTO) {
        // 1. 先核对字段范围，再按实际写入的 JSON 计算字节数。
        checkConfigValue(configKey, configDTO);
        String json = writeConfigValue(configDTO.getConfigValue());
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_CONFIG_BYTES) {
            throw new IllegalArgumentException("配置内容不能超过 16 KiB");
        }

        // 2. 显式更新说明，传 null 时清空。首次保存也只允许预定义的键。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:config:update");
        configMapper.insertOrUpdate(BlogSiteConfig.builder()
                .configKey(configKey)
                .configValue(json)
                .description(configDTO.getDescription())
                .isPublic(configDTO.getIsPublic())
                .build());
        return toConfig(configMapper.selectById(configKey));
    }

    /**
     * 按键核对字段全集，禁止给互动策略开启公开标记。
     *
     * @param key 配置键
     * @param configDTO 待保存的配置
     */
    private void checkConfigValue(String key, ConfigDTO configDTO) {
        Map<String, Object> value = configDTO.getConfigValue();
        // 1. 站点资料只允许展示字段，日期留空时保留空值。
        if ("site".equals(key)) {
            if (!SITE_FIELDS.equals(value.keySet())) {
                throw new IllegalArgumentException("请提交完整的站点配置");
            }
            if (checkText(value.get("title"), 100).isBlank()) {
                throw new IllegalArgumentException("站点标题不能为空");
            }
            checkText(value.get("description"), 500);
            checkText(value.get("icp"), 100);
            checkText(value.get("publicSecurityRecord"), 100);
            return;
        }

        // 2. 评论和留言策略不能公开，两个开关都要明确提交。
        if (!KEYS.contains(key) || configDTO.getIsPublic() != 0 || !POLICY_FIELDS.equals(value.keySet())
                || !(value.get("enabled") instanceof Boolean) || !(value.get("reviewRequired") instanceof Boolean)) {
            throw new IllegalArgumentException("互动策略必须私有且包含两个布尔开关");
        }
    }

    /**
     * 核对站点配置中的文本字段，不能把数字或嵌套对象当作字符串。
     *
     * @param value 原始字段值
     * @param maxLength 最大字符数
     * @return 通过校验的文本
     */
    private String checkText(Object value, int maxLength) {
        if (!(value instanceof String text) || text.length() > maxLength) {
            throw new IllegalArgumentException("站点配置字段类型或长度不合法");
        }
        return text;
    }

    /**
     * 把数据库 JSON 还原为对象，避免客户端二次解析。
     *
     * @param config 配置记录
     * @return 后台配置
     */
    private ConfigVO toConfig(BlogSiteConfig config) {
        ConfigVO result = new ConfigVO();
        BeanUtil.copyProperties(config, result, "configValue");
        result.setConfigValue(readConfigValue(config.getConfigValue()));
        return result;
    }

    /**
     * 日期按接口格式校验，另存一份入库数据，保留请求原值供审计使用。
     *
     * @param value 已核对字段范围的配置对象
     * @return 可写入配置表的 JSON
     */
    private String writeConfigValue(Map<String, Object> value) {
        Object startDate = value.get("startDate");
        if (startDate == null) {
            return jsonMapper.writeValueAsString(value);
        }
        if (!(startDate instanceof String text)) {
            throw new IllegalArgumentException("建站日期必须为日期文本");
        }
        Map<String, Object> stored = new LinkedHashMap<>(value);
        try {
            stored.put("startDate", apiTimeFormats.parseDate(text).toString());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("请填写有效的建站日期");
        }
        return jsonMapper.writeValueAsString(stored);
    }

    /**
     * 还原后台配置，互动策略和未设置建站日期的资料原样返回。
     *
     * @param json 数据库配置内容
     * @return 按当前接口格式展示的配置对象
     */
    private Map<String, Object> readConfigValue(String json) {
        Map<String, Object> value = jsonMapper.readValue(json, new TypeReference<>() {});
        if (value.get("startDate") instanceof String date) {
            value.put("startDate", LocalDate.parse(date).format(apiTimeFormats.getDate()));
        }
        return value;
    }
}
