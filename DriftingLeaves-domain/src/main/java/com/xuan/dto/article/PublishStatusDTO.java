package com.xuan.dto.article;

import com.xuan.dto.BatchIdsDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文章状态，1 发布、2 下架。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PublishStatusDTO extends BatchIdsDTO {

    /**
     * 文章状态，1 发布、2 下架
     */
    @NotNull
    @Min(1)
    @Max(2)
    private Integer status;
}
