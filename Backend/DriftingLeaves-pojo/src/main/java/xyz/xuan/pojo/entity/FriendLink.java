package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 友情链接
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class FriendLink extends BaseEntity {

    // 友链 ID
    private Long id;

    // 申请人 ID，管理员直接添加或申请账号删除后为空
    private Long userId;

    // 所属分组 ID，空表示未分组
    private Long groupId;

    // 网站名称
    private String name;

    // 网站地址
    private String url;

    // 网站简介
    private String description;

    // 友链 Logo 对象键或 HTTP(S) 地址
    private String logo;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 是否展示已通过的友链，1 显示，0 隐藏
    private Integer isVisible;

    // 组内顺序，数值越小越靠前
    private Integer orderNum;
}
