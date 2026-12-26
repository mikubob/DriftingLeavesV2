package com.xuan.dto.page;

import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * 支持关键词筛选的分页查询参数。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public abstract class KeywordPageQueryDTO extends PageQueryDTO {

    /**
     * 查询关键词，去除首尾空白后校验长度。
     */
    @Size(min = 1, max = 100)
    private String keyword;

    /**
     * 设置查询关键词。
     *
     * @param keyword 查询关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
