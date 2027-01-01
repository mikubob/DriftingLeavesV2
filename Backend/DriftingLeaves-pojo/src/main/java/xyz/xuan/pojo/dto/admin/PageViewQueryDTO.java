package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分站访问明细筛选条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PageViewQueryDTO extends StatisticsQueryDTO {

    // 访客 ID，空表示全部访客
    @Positive
    private Long visitorId;

    // 文章 ID，空表示全部页面
    @Positive
    private Long articleId;
}
