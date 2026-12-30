package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量删除动作权限
 */
@Data
public class PermissionDeleteDTO {

    // 权限 ID 列表，去重前最多 100 项
    @NotNull
    @Size(min = 1, max = 100)
    private List<@NotNull @Positive Long> ids;
}
