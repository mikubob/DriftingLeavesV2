package com.xuan.dto.system;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台账号分页筛选参数。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryDTO extends KeywordPageQueryDTO {

    /** 指定的账号 ID。 */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String id;

    /** 已分配的角色 ID。 */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String roleId;

    /** 账号状态，0 停用、1 启用。 */
    @Min(0)
    @Max(1)
    private Integer status;
}
