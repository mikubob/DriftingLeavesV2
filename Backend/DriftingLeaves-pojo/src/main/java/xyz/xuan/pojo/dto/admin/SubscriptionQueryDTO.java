package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.KeywordPageQuery;

/**
 * 订阅分页查询条件
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SubscriptionQueryDTO extends KeywordPageQuery {

    // 订阅状态，1 已订阅，0 已退订，空表示不限
    @Min(0)
    @Max(1)
    private Integer isSubscribed;

    // 管理员暂停投递，1 暂停，0 正常，空表示不限
    @Min(0)
    @Max(1)
    private Integer isDisabled;
}
