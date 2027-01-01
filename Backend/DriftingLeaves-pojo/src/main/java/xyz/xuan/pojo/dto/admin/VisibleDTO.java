package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量修改显示状态
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VisibleDTO extends BatchIdDTO {

    // 是否显示，0 隐藏，1 显示
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isVisible;
}
