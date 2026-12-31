package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 后台批量删除参数
 */
@Data
public class BatchDeleteDTO {

    // 待删除的记录 ID，去重前最多 100 项
    @NotNull
    @Size(min = 1, max = 100)
    private List<@NotNull @Positive Long> ids;
}
