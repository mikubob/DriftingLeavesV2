package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import xyz.xuan.pojo.enums.ArticleStatusEnum;

/**
 * 文章审核结果
 */
@Data
public class ArticleReviewDTO {

    // 2 通过并发布，3 驳回
    @NotNull
    @Min(2)
    @Max(3)
    private Integer decision;

    // 驳回时必填，通过时留空
    @Size(max = 500)
    private String rejectReason;

    /**
     * 驳回原因须与审核结果一致
     *
     * @return 是否符合审核要求
     */
    @AssertTrue
    public boolean isRejectReasonValid() {
        if (decision != null && decision == ArticleStatusEnum.REJECTED.getCode()) {
            return StrUtil.isNotBlank(rejectReason);
        }
        return StrUtil.isBlank(rejectReason);
    }
}
