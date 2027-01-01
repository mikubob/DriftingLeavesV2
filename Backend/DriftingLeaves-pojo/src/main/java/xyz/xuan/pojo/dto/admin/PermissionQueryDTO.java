package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 动作权限分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PermissionQueryDTO extends KeywordPageQuery {

    // 所属菜单 ID
    @Positive
    private Long menuId;

    // 权限状态，1 启用，0 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;
}
