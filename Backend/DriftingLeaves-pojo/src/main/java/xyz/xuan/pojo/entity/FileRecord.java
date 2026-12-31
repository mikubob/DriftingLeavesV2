package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * OSS 上传文件
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("`file`")
public class FileRecord {

    // 文件 ID
    private Long id;

    // 当前 OSS 桶内的唯一对象键，区分大小写
    private String objectKey;

    // 上传时的原始文件名，不含本地路径
    private String originalName;

    // 对象键末尾的文件名，含扩展名
    private String storedName;

    // 文件媒体类型，如 image/webp
    private String mimeType;

    // 文件大小，单位为字节
    private Long sizeBytes;

    // 上传用途，由上传入口决定
    private String purpose;

    // 上传时的业务记录 ID，尚未关联时为空
    private Long businessId;

    // 上传人 ID，账号删除后保留
    private Long uploaderId;

    // 上传时间
    @TableField(fill = FieldFill.INSERT, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createTime;
}
