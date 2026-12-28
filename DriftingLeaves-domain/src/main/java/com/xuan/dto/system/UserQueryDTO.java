package com.xuan.dto.system;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 按账号 ID、关键词、所属角色和状态分页查询账号。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryDTO extends KeywordPageQueryDTO {

    /**
     * 指定的账号 ID
     */
    private Long id;

    /**
     * 已分配的角色 ID
     */
    private Long roleId;

    /**
     * 账号状态，0停用、1启用
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
