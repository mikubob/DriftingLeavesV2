package com.xuan.dto.article;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 公开文章检索条件，不同维度取交集。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleQueryDTO extends KeywordPageQueryDTO {

    /** 分类 ID，省略时可按别名筛选。 */
    private Long categoryId;

    /** 分类别名，省略时可按 ID 筛选。 */
    @Size(max = 100)
    @Pattern(regexp = "[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*")
    private String category;

    /** 标签 ID，省略时可按别名筛选。 */
    private Long tagId;

    /** 标签别名，省略时可按 ID 筛选。 */
    @Size(max = 100)
    @Pattern(regexp = "[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*")
    private String tag;

    /** 作者账号 ID，省略时不限作者。 */
    private Long authorId;

    /** 首次发布月份，格式为 yyyy-MM，省略时不限月份。 */
    @Pattern(regexp = "[0-9]{4}-(?:0[1-9]|1[0-2])")
    private String month;

    /**
     * 核对分类的两种定位方式。
     *
     * @return 未同时指定分类 ID 和别名时为真
     */
    @AssertTrue(message = "分类 ID 和别名只能选择一项")
    public boolean isCategoryFilterValid() {
        return categoryId == null || category == null;
    }

    /**
     * 核对标签的两种定位方式。
     *
     * @return 未同时指定标签 ID 和别名时为真
     */
    @AssertTrue(message = "标签 ID 和别名只能选择一项")
    public boolean isTagFilterValid() {
        return tagId == null || tag == null;
    }
}
