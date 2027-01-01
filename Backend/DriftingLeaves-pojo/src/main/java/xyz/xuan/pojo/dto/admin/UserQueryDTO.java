package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 用户分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryDTO extends KeywordPageQuery {

    // 用户状态，1 启用，0 禁用，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;

    // 已关联的角色 ID，含停用角色
    @Positive
    private Long roleId;
}
