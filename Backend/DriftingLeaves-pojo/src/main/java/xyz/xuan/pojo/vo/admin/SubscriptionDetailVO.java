package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 后台订阅详情
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SubscriptionDetailVO extends SubscriptionListVO {

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
