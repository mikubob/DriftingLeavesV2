package com.xuan.dto;

import com.xuan.utils.IdUtil;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * ID 列表参数类，按提交顺序保存目标 ID，完整排序不限制条数。
 */
@Data
public class IdListDTO {

    /**
     * 按提交顺序排列的目标 ID 列表，至少一项且不能重复
     */
    @NotEmpty
    private List<Long> ids;

    /**
     * 校验 ID 的格式和唯一性，并转换为 Long 列表。
     *
     * @param ids 按提交顺序排列的 ID 字符串列表
     * @throws IllegalArgumentException 列表为 null、ID 重复或无法转换为有效的正整数主键
     */
    public void setIds(List<String> ids) {
        this.ids = IdUtil.parseIds(ids);
    }
}
