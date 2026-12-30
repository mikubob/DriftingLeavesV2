package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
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
@TableName("friend_link")
public class FriendLink extends BaseEntity {

    // 友链 ID
    private Long id;

    // 友链申请人 ID
    private Long userId;

    // 所属分组 ID，空表示未分组
    private Long groupId;

    // 网站名称
    private String name;

    // 网站地址
    private String url;

    // 网站简介
    private String description;

    // 网站头像或 Logo 地址
    private String logo;

    // 0 待审核，1 已通过，2 已驳回
    private Integer status;

    // 是否展示已通过的友链，1 显示，0 隐藏
    private Integer isVisible;

    // 组内顺序，数值越小越靠前
    private Integer orderNum;
}
