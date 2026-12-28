package com.xuan.dto.site;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 友链筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class LinkQueryDTO extends PageQueryDTO {

    /**
     * 精确匹配的记录 ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String id;

    /**
     * 按名称或标题查找的关键词
     */
    @Size(min = 1, max = 100)
    private String keyword;

    /**
     * 审核状态，0 待审、1 展示、2 驳回或下架
     */
    @Min(0)
    @Max(2)
    private Integer status;

    /**
     * 记录最初的创建来源
     */
    @Pattern(regexp = "ADMIN|APPLICATION")
    private String source;

    /**
     * 当前绑定的账号 ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String applicantId;

    /**
     * 去掉关键词首尾空白。
     *
     * @param keyword 输入的关键词
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword == null ? null : keyword.strip();
    }
}
