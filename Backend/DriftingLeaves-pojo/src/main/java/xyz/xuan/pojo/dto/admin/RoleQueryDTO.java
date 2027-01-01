package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 角色分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RoleQueryDTO extends KeywordPageQuery {

    // 角色状态，1 启用，0 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;
}
