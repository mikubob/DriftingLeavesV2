package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 文章发布设置
 */
@Data
public class ArticlePublicationDTO {

    // 1 发布，0 下架
    @NotNull
    @Min(0)
    @Max(1)
    private Integer published;
}
