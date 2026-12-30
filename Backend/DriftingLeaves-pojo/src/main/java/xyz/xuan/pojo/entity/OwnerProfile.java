package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 站长公开资料
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@TableName("owner_profile")
public class OwnerProfile extends BaseEntity {

    // 站点 ID
    @TableId(type = IdType.INPUT)
    private Long siteId;

    // 站长公开昵称
    private String nickname;

    // 站长头像 OSS 对象键
    private String avatar;

    // 站长个人简介
    private String intro;

    // 资料卡背景图 OSS 对象键
    private String cardBackground;
}
