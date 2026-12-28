package com.xuan.dto.discussion;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台留言筛选参数，省略父级时平铺所有层级。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminMessageQueryDTO extends PageQueryDTO {

    /**
     * 精确查询的留言 ID
     */
    private Long id;

    /**
     * 发言人账号 ID
     */
    private Long userId;

    /**
     * 审核状态，0 待审核，1 通过，2 驳回
     */
    @Pattern(regexp = "[012]")
    private String status;

    /**
     * 传 0 只查根留言，省略时包含回复
     */
    @Pattern(regexp = "0")
    private String parentId;

    /**
     * 私密状态，0 公开，1 悄悄话
     */
    @Pattern(regexp = "[01]")
    private String isSecret;

    /**
     * 留言时间起点，包含该时刻
     */
    private LocalDateTime begin;

    /**
     * 留言时间终点，不含该时刻
     */
    private LocalDateTime end;
}
