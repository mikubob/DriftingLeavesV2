package com.xuan.dto.discussion;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 后台对话分页，未指定页码时按目标所在的位置计算。
 */
@Data
public class ConversationQueryDTO {

    /**
     * 回复页码，省略时定位到目标所在页
     */
    @Min(1)
    @Max(100000)
    private Integer page;

    /**
     * 每页回复数，默认 20，最多 50
     */
    @NotNull
    @Min(1)
    @Max(50)
    private Integer pageSize = 20;
}
