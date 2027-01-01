package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 后台留言分页条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageQueryDTO extends KeywordPageQuery {

    // 讨论范围，0 公开，1 私密，空表示不限
    @Min(0)
    @Max(1)
    private Integer isPrivate;

    // 审核状态，0 待审核，1 已通过，空表示不限
    @Min(0)
    @Max(1)
    private Integer status;
}
