package com.xuan.dto.stats;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 访客地域与有效封禁筛选。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VisitorQueryDTO extends PageQueryDTO {

    /**
     * 精确查询的访客 ID
     */
    private Long id;

    /**
     * 最近访问地址所属国家或地区
     */
    @Size(max = 64)
    private String country;

    /**
     * 最近访问地址所属省份
     */
    @Size(max = 64)
    private String province;

    /**
     * 最近访问地址所属城市
     */
    @Size(max = 64)
    private String city;

    /**
     * 有效封禁状态，1 封禁中，0 未封禁或已过期
     */
    @Pattern(regexp = "[01]")
    private String isBlocked;
}
