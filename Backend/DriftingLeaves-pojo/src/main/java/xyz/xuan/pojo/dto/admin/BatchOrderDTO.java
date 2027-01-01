package xyz.xuan.pojo.dto.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 批量调整显示顺序
 */
@Data
public class BatchOrderDTO {

    // 本次调整的排序项
    @NotNull
    @Size(min = 1, max = 100)
    private List<@NotNull @Valid OrderItemDTO> items;

    /**
     * 排序值可以相同，每条记录只能指定一次顺序
     *
     * @return 业务 ID 是否互不重复
     */
    @AssertTrue
    public boolean isIdUnique() {
        if (items == null) {
            return true;
        }
        Set<Long> ids = new HashSet<>();
        for (OrderItemDTO item : items) {
            if (item == null) {
                continue;
            }
            boolean added = ids.add(item.getId());
            if (!added) {
                return false;
            }
        }
        return true;
    }
}
