package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.PageQuery;

/**
 * 博客文章归档查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleArchiveQueryDTO extends PageQuery {

    // 首次发布月份，省略时查询全部
    @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])")
    private String month;
}
