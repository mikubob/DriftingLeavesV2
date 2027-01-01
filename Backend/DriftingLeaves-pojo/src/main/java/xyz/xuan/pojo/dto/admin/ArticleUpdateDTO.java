package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 编辑已有文章
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleUpdateDTO extends ArticleDTO {

    // 全站编辑可设置置顶，0 取消，1 置顶，空表示保留原值
    @Min(0)
    @Max(1)
    private Integer isTop;
}
