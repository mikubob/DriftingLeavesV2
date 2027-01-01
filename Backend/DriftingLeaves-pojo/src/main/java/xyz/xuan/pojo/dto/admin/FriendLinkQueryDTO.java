package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 后台友链分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkQueryDTO extends KeywordPageQuery {

    // 审核状态，0 待审核，1 已通过
    @Min(0)
    @Max(1)
    private Integer status;

    // 所属分组 ID
    @Positive
    private Long groupId;

    // 显示状态，0 隐藏，1 显示
    @Min(0)
    @Max(1)
    private Integer isVisible;
}
