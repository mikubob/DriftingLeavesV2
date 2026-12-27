package com.xuan.vo.system;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * <p>
 * 角色摘要视图类 - 返回角色基本资料和数据范围，不包含授权列表。
 * </p>
 */
@Data
public class RoleSummaryVO {

    /**
     * 角色ID
     */
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Long roleId;

    /**
     * 角色码
     */
    private String roleCode;

    /**
     * 角色显示名称
     */
    private String roleName;

    /**
     * 角色数据范围，SELF仅本人，ALL全部
     */
    private String dataScope;

    /**
     * 角色说明
     */
    private String description;

    /**
     * 角色状态，0停用、1启用
     */
    private Integer status;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
