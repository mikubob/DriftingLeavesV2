package com.xuan.service.site.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xuan.dto.site.ConfigDTO;
import com.xuan.entity.site.BlogSiteConfig;
import com.xuan.json.site.SiteConfigCodec;
import com.xuan.mapper.site.ConfigMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.service.site.IConfigService;
import com.xuan.vo.site.ConfigVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 维护站点展示信息和两项私有互动策略。
 */
@Service
@RequiredArgsConstructor
public class ConfigServiceImpl implements IConfigService {

    private static final List<String> KEYS = List.of("site", "comment", "message");
    private static final Set<String> SITE_FIELDS = Set.of(
            "title", "description", "icp", "publicSecurityRecord", "startDate");
    private static final Set<String> POLICY_FIELDS = Set.of("enabled", "reviewRequired");
    private static final int MAX_CONFIG_BYTES = 16 * 1024;

    private final ConfigMapper configMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SiteConfigCodec siteConfigCodec;

    /**
     * 只读取约定的配置键，避免把其他内部配置带进后台列表。
     *
     * @param configKey 指定键，省略时读取全部三种配置
     * @return 已保存的配置列表
     */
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

    /**
     * 按配置键保存完整对象，策略修改只影响后续互动。
     *
     * @param configKey 配置键
     * @param configDTO 配置内容、说明和公开标记
     * @return 保存后的配置
     */
    @Override
    @Transactional
    public ConfigVO updateSiteConfig(String configKey, ConfigDTO configDTO) {
        // 1. 先核对字段范围，再按实际写入的 JSON 计算字节数。
        checkConfigValue(configKey, configDTO);
        String json = siteConfigCodec.write(configDTO.getConfigValue());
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
        result.setConfigKey(config.getConfigKey());
        result.setConfigValue(siteConfigCodec.read(config.getConfigValue()));
        result.setDescription(config.getDescription());
        result.setIsPublic(config.getIsPublic());
        result.setUpdateTime(config.getUpdateTime());
        return result;
    }
}
