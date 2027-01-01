package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台社交链接列表项和详情
 */
@Data
public class SocialLinkVO {

    // 社交链接 ID
    private Long id;

    // 链接名称
    private String name;

    // 图标类型，1 内置图标，2 自定义图片
    private Integer iconType;

    // 内置图标名称或图标对象键
    private String icon;

    // 自定义图标预览地址，内置图标或文件已删除时为空
    private String iconUrl;

    // 动作类型，1 网址，2 邮箱，3 二维码，4 复制账号
    private Integer actionType;

    // 网址、公开邮箱、二维码对象键或账号文本
    private String actionValue;

    // 二维码预览地址，其他动作或文件已删除时为空
    private String actionUrl;

    // 显示顺序，数值越小越靠前
    private Integer orderNum;

    // 显示状态，0 隐藏，1 显示
    private Integer isVisible;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
