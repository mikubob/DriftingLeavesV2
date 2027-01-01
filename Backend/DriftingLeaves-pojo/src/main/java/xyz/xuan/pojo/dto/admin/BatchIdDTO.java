package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量业务 ID 请求参数
 */
@Data
public class BatchIdDTO {

    // 业务 ID，去重前最多 100 项
    @NotNull
    @Size(min = 1, max = 100)
    private List<@NotNull @Positive Long> ids;
}
