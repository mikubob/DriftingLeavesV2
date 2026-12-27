package com.xuan.dto.media;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 文件查询参数类 - 按文件名、上传者和文件类型分页查询文件库。
 * 查询条件只在当前账号有权查看的文件范围内生效。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FileQueryDTO extends KeywordPageQueryDTO {

    /**
     * 上传者账号ID，不传时查询当前权限范围内的所有上传者
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String uploaderId;

    /**
     * 文件MIME类型，如image/png，按完整类型匹配
     */
    @Size(max = 100)
    @Pattern(regexp = "[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+_-]+")
    private String mimeType;
}
