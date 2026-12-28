package com.xuan.validator.site;

import com.xuan.service.media.IFileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 社交和技能图标共用前端注册表，图片交给文件服务核验。
 */
@Component
public class SiteIconValidator {

    private static final Pattern ICON_KEY = Pattern.compile("[a-zA-Z0-9_-]+");

    private final Set<String> iconKeys;
    private final IFileService fileService;

    /**
     * 读取当前部署允许的图标键。
     *
     * @param iconKeys 前端已注册的键名
     * @param fileService 展示图校验服务
     */
    public SiteIconValidator(@Value("${app.icon-keys}") Set<String> iconKeys, IFileService fileService) {
        this.iconKeys = iconKeys;
        this.fileService = fileService;
    }

    /**
     * 共享图标键的写法，读取旧数据时不按当前注册表重新校验。
     *
     * @param icon 已提交或保存的图标值
     * @return 是否为图标键形式
     */
    public boolean isIconKey(String icon) {
        return ICON_KEY.matcher(icon).matches();
    }

    /**
     * 只允许已注册的图标键、公开图片或空值。
     *
     * @param icon 需要保存的图标
     */
    public void check(String icon) {
        if (icon == null) {
            return;
        }
        if (isIconKey(icon)) {
            if (!iconKeys.contains(icon)) {
                throw new IllegalArgumentException("图标键未注册");
            }
            return;
        }
        fileService.checkPublicImage(icon);
    }
}
