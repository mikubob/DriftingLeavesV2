package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 分类与标签的分页筛选条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CategoryTagQueryDTO extends KeywordPageQuery {

    // 显示状态，0 隐藏，1 显示，空表示不限
    @Min(0)
    @Max(1)
    private Integer isVisible;
}
