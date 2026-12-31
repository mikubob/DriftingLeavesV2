package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台文件列表项
 */
@Data
public class FileRecordVO {

    // 文件 ID
    private Long id;

    // 不含路径的原文件名
    private String originalName;

    // 不含目录的存储文件名
    private String storedName;

    // 实际媒体类型
    private String mimeType;

    // 文件大小，单位为字节
    private Long sizeBytes;

    // 上传用途
    private String purpose;

    // 上传时的业务记录 ID，未知时为空
    private Long businessId;

    // 实际上传人 ID
    private Long uploaderId;

    // 上传时间
    private LocalDateTime createTime;
}
