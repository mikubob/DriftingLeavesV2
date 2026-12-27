package com.xuan.dto.page;

import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

/**
 * <p>
 * 关键词分页参数类 - 在分页条件中增加可选的关键词筛选。
 * </p>
 */
@Data
@SuperBuilder
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public abstract class KeywordPageQueryDTO extends PageQueryDTO {

    /**
     * 查询关键词，去除首尾空白后校验长度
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
