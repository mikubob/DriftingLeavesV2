package com.xuan.dto.media;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * <p>
 * 文件上传参数类 - 指定单个文件的用途和公开标记。
 * 文件内容由控制器从表单的 {@code file} 字段单独接收。
 * </p>
 */
@Data
public class FileUploadDTO {

    /**
     * 上传用途，如ARTICLE_COVER、SONG或LYRIC，未指定时按文件类型推断
     */
    @Pattern(regexp = "[A-Z_]{1,24}")
    private String usage;

    /**
     * 是否公开展示图片，0不公开，1公开，默认值为0，仅图片允许公开
     */
    @Pattern(regexp = "[01]")
    private String publicImage;
}
