package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台友链详情和申请人联系方式
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkDetailVO extends FriendLinkListVO {

    // 申请人 ID，直接添加或账号已删除时为空
    private Long userId;

    // 申请人当前已验证邮箱，未验证时为空
    private String contactEmail;
}
