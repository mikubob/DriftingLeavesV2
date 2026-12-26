package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.Instant;

/**
 * 后台角色摘要，不包含授权列表。
 */
@Data
public class RoleSummaryVO {

    /** 角色 ID。 */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long roleId;

    /** 角色码。 */
    private String roleCode;

    /** 角色显示名称。 */
    private String roleName;

    /** 角色数据范围。 */
    private String dataScope;

    /** 角色说明。 */
    private String description;

    /** 角色状态，0 停用、1 启用。 */
    private Integer status;

    /** 创建时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant createTime;

    /** 更新时间。 */
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    private Instant updateTime;
}
