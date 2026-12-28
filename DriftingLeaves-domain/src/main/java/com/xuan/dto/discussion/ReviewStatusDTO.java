package com.xuan.dto.discussion;

import com.xuan.dto.BatchIdsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 评论与留言审核结果，只能通过或驳回。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ReviewStatusDTO extends BatchIdsDTO {

    /**
     * 本批提交的审核结果，1 通过，2 驳回
     */
    @NotNull
    @Min(1)
    @Max(2)
    private Integer status;
}
