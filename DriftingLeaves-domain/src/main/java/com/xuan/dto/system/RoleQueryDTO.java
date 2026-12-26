package com.xuan.dto.system;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 后台角色筛选参数。
 */
@Data
public class RoleQueryDTO {

    /** 角色码或名称关键词。 */
    @Size(min = 1, max = 64)
    private String keyword;

    /** 角色状态，0 停用、1 启用。 */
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
