package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 后台经历分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ExperienceQueryDTO extends KeywordPageQuery {

    // 所属类型 ID
    @Positive
    private Long typeId;

    // 显示状态，0 隐藏，1 显示
    @Min(0)
    @Max(1)
    private Integer isVisible;
}
