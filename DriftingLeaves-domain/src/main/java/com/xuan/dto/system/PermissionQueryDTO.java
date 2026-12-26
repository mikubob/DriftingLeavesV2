package com.xuan.dto.system;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台权限字典筛选参数。
 */
@Data
public class PermissionQueryDTO {

    /** 指定的权限 ID，仍按列表返回。 */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String id;

    /** 权限码或名称关键词。 */
    @Size(min = 1, max = 100)
    private String keyword;

    /** 所属模块。 */
    @Pattern(regexp = "[a-z][a-z0-9_]{0,31}")
    private String module;

    /** 权限状态，0 停用、1 启用。 */
    @Min(0)
    @Max(1)
    private Integer status;

    /**
     * 去除关键词首尾空白。
     *
     * @param keyword 查询关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
