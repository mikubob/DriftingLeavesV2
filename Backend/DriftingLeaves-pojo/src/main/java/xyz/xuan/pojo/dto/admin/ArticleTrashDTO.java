package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量回收或恢复文章
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ArticleTrashDTO extends BatchIdDTO {

    // 1 移入回收站，0 恢复为草稿
    @NotNull
    @Min(0)
    @Max(1)
    private Integer inTrash;
}
