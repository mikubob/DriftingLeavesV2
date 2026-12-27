package com.xuan.vo.media;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigInteger;
import java.time.LocalDateTime;

/**
 * <p>
 * 文件视图类 - 返回文件库列表项和单文件上传结果。
 * 对应 {@code BlogFile}，不返回存储桶名称、对象键和文件内容。
 * </p>
 */
@Data
public class FileVO {

    /**
     * 文件ID，关联blog_file.file_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long fileId;

    /**
     * 上传者用户ID，关联sys_user.user_id
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long uploaderId;

    /**
     * 上传时的原始文件名，仅用于展示
     */
    private String originalName;

    /**
     * 服务端生成的存储文件名，包含扩展名，不含目录
     */
    private String storedName;

    /**
     * 校验后的文件MIME类型，如image/png
     */
    private String mimeType;

    /**
     * 实际存储的文件大小，单位字节，压缩后以压缩结果为准
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private BigInteger sizeBytes;

    /**
     * 存储类型，local本地存储、oss对象存储
     */
    private String storageType;

    /**
     * 文件上传记录创建时间
     */
    private LocalDateTime createTime;

    /**
     * 上传时确定的文件用途，取自blog_file.upload_usage
     */
    private String usage;

    /**
     * 是否为公开展示图，由存储分区和图片类型共同确定
     */
    private boolean publicImage;

    /**
     * 公开展示图的绝对访问地址，受限文件为空
     */
    private String url;

    /**
     * 后台预览路径，读取时需校验文件查询权限和上传者范围
     */
    private String previewUrl;
}
