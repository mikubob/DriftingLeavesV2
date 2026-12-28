package com.xuan.service.site.impl;

import com.xuan.service.media.IFileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 社交和技能图标共用前端注册表，图片交给文件服务核验。
 */
@Component
class SiteIconValidator {

    private final Set<String> iconKeys;
    private final IFileService fileService;

    /**
     * 读取当前部署允许的图标键。
     *
     * @param iconKeys 前端已注册的键名
     * @param fileService 展示图校验服务
     */
    SiteIconValidator(@Value("${app.icon-keys}") Set<String> iconKeys, IFileService fileService) {
        this.iconKeys = iconKeys;
        this.fileService = fileService;
    }

    /**
     * 只允许已注册的图标键、公开图片或空值。
     *
     * @param icon 需要保存的图标
     */
    void check(String icon) {
        if (icon == null) {
            return;
        }
        if (icon.matches("[a-zA-Z0-9_-]+")) {
            if (!iconKeys.contains(icon)) {
                throw new IllegalArgumentException("图标键未注册");
            }
            return;
        }
        fileService.checkPublicImage(icon);
    }
}
