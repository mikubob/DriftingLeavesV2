package com.xuan.dto.discussion;

import com.xuan.dto.page.PageQueryDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台评论筛选参数，省略父级时平铺所有层级。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminCommentQueryDTO extends PageQueryDTO {

    /**
     * 精确查询的评论 ID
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
     * 传 0 只查根评论，省略时包含回复
     */
    @Pattern(regexp = "0")
    private String parentId;

    /**
     * 所属文章 ID
     */
    private Long articleId;

    /**
     * 评论列表每页最多 50 条。
     *
     * @return 本次查询的每页条数
     */
    @Override
    @Max(50)
    public Integer getPageSize() {
        return super.getPageSize();
    }
}
