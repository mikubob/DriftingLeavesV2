package xyz.xuan.common.utils;

import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import lombok.experimental.UtilityClass;
import xyz.xuan.common.exception.BusinessException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 上传文件名和 OSS 对象键处理
 */
@UtilityClass
public class FileUtils {

    private final Pattern OBJECT_KEY_PART_PATTERN = Pattern.compile("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*");
    private final Pattern FILE_EXTENSION_PATTERN = Pattern.compile("[a-zA-Z0-9]{1,16}");

    /**
     * 去掉上传时携带的本地路径，保留原文件名
     *
     * @param filename 上传文件名
     * @return 不含路径的文件名
     * @throws BusinessException 文件名无效
     */
    public String getOriginalName(String filename) {
        if (filename == null) {
            throw new BusinessException(400, "文件名不能为空");
        }
        int lastSeparatorIndex = Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\'));
        String originalFilename = filename.substring(lastSeparatorIndex + 1).strip();
        boolean reservedName = StrUtil.equalsAny(originalFilename, "", ".", "..");
        if (reservedName || originalFilename.length() > 255) {
            throw new BusinessException(400, "文件名无效");
        }
        boolean hasControlCharacter = originalFilename.codePoints().anyMatch(Character::isISOControl);
        if (hasControlCharacter) {
            throw new BusinessException(400, "文件名无效");
        }
        return originalFilename;
    }

    /**
     * 提取小写扩展名
     *
     * @param filename 上传文件名
     * @return 不含点号的扩展名，无扩展名时返回空串
     * @throws BusinessException 文件名无效
     */
    public String getExtension(String filename) {
        String originalFilename = getOriginalName(filename);
        int lastDotIndex = originalFilename.lastIndexOf('.');
        if (lastDotIndex <= 0) {
            return "";
        }
        return originalFilename.substring(lastDotIndex + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 按已校验的文件格式生成随机存储文件名
     *
     * @param extension 不含点号的扩展名
     * @return 含扩展名的存储文件名
     * @throws BusinessException 扩展名无效
     */
    public String generateStoredName(String extension) {
        if (!ReUtil.isMatch(FILE_EXTENSION_PATTERN, extension)) {
            throw new BusinessException(400, "文件扩展名无效");
        }
        return IdUtil.simpleUUID() + "." + extension.toLowerCase(Locale.ROOT);
    }

    /**
     * 校验本站生成的相对对象键，排除外链、路径回退和临时签名
     *
     * @param objectKey 对象键
     * @return 是否合法
     */
    public boolean isValidObjectKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return false;
        }
        if (objectKey.length() > 512) {
            return false;
        }
        var objectKeyParts = StrUtil.split(objectKey, '/');
        String filename = objectKeyParts.getLast();
        if (filename.length() > 255) {
            return false;
        }
        for (String part : objectKeyParts) {
            if (!ReUtil.isMatch(OBJECT_KEY_PART_PATTERN, part)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 从对象键提取存储文件名
     *
     * @param objectKey 对象键
     * @return 不含目录的存储文件名
     * @throws BusinessException 对象键无效
     */
    public String getStoredName(String objectKey) {
        if (!isValidObjectKey(objectKey)) {
            throw new BusinessException(400, "文件对象键无效");
        }
        return FileNameUtil.getName(objectKey);
    }
}
