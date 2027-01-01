package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 社交链接分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SocialLinkQueryDTO extends KeywordPageQuery {

    // 动作类型，1 网址，2 邮箱，3 二维码，4 复制账号
    @Min(1)
    @Max(4)
    private Integer actionType;

    // 显示状态，0 隐藏，1 显示
    @Min(0)
    @Max(1)
    private Integer isVisible;
}
