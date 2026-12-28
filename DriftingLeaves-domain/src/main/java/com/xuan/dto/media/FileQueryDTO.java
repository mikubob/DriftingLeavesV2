package com.xuan.dto.media;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按文件名、上传者和文件类型分页查询文件库。
 * 查询条件只在当前账号有权查看的文件范围内生效。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FileQueryDTO extends KeywordPageQueryDTO {

    /**
     * 上传者账号 ID，不传时查询当前权限范围内的所有上传者
     */
    private Long uploaderId;

    /**
     * 文件MIME类型，如image/png，按完整类型匹配
     */
    @Size(max = 100)
    @Pattern(regexp = "[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+_-]+")
    private String mimeType;
}
