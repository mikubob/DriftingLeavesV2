package com.xuan.dto.system;

import com.xuan.dto.page.KeywordPageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * <p>
 * 账号查询参数类 - 按账号ID、关键词、所属角色和状态分页查询账号。
 * </p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UserQueryDTO extends KeywordPageQueryDTO {

    /**
     * 指定的账号ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String id;

    /**
     * 已分配的角色ID
     */
    @Pattern(regexp = "[1-9][0-9]{0,18}")
    @Max(Long.MAX_VALUE)
    private String roleId;

    /**
     * 账号状态，0停用、1启用
     */
    @Min(0)
    @Max(1)
    private Integer status;
}
