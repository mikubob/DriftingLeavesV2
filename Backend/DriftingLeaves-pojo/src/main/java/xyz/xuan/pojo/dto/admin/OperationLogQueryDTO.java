package xyz.xuan.pojo.dto.admin;

import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.enums.OperationType;

/**
 * 后台操作日志分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationLogQueryDTO extends LogPageQuery {

    // 操作名称，如编辑、设置角色
    @Size(max = 64)
    private String action;

    // 操作对象类型
    @Size(max = 64)
    private String targetType;

    // 目标业务 ID 或 IP 地址
    @Size(max = 128)
    private String targetId;

    /**
     * 按日志记录的中文名称校验操作类型
     *
     * @return 未指定或与操作名称一致时通过
     */
    @AssertTrue
    public boolean isActionValid() {
        if (StrUtil.isBlank(action)) {
            return true;
        }
        return EnumUtil.getBy(OperationType.class, OperationType::getDescription, action) != null;
    }
}
