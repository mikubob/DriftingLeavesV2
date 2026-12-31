package xyz.xuan.pojo.vo;

import lombok.Data;

/**
 * 图片上传结果
 */
@Data
public class ImageUploadVO {

    // 表单保存的 OSS 对象键
    private final String key;

    // 图片预览签名地址
    private final String url;
}
