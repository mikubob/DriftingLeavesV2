package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 文章回收站保留设置
 */
@Data
public class ArticleTrashDaysDTO {

    // 新移入文章的保留天数，0 不自动清理
    @NotNull
    @Min(0)
    @Max(65535)
    private Integer articleTrashDays;
}
