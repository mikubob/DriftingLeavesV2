package com.xuan.vo.site;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 后台站点配置视图。
 */
@Data
public class ConfigVO {

    /**
     * 配置键
     */
    private String configKey;

    /**
     * 配置内容
     */
    private Map<String, Object> configValue;

    /**
     * 配置说明
     */
    private String description;

    /**
     * 公开标记
     */
    private Integer isPublic;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
