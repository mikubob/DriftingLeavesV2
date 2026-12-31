package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 站长社交链接
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class SocialLink extends BaseEntity {

    // 社交链接 ID
    private Long id;

    // 平台或链接名称
    private String name;

    // 图标类型，1 前端内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或自定义图标 OSS 对象键
    private String icon;

    // 点击操作，1 打开网址，2 发送邮件，3 展示二维码，4 复制账号
    private Integer actionType;

    // 操作目标，按点击操作保存网址、邮箱、二维码 OSS 对象键或账号
    private String actionValue;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 博客、个人首页和简历的展示状态，1 显示，0 隐藏
    private Integer isVisible;
}
