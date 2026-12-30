package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 友链分组
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("friend_link_group")
public class FriendLinkGroup extends BaseEntity {

    // 分组 ID
    private Long id;

    // 分组名称
    private String name;

    // 分组顺序，数值越小越靠前
    private Integer orderNum;
}
