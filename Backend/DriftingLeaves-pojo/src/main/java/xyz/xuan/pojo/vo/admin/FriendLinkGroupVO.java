package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 后台友链分组列表项
 */
@Data
public class FriendLinkGroupVO {

    // 分组 ID
    private Long id;

    // 分组名称
    private String name;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;
}
