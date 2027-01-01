package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台友链列表项
 */
@Data
public class FriendLinkListVO {

    // 友链 ID
    private Long id;

    // 网站名称
    private String name;

    // 网站地址
    private String url;

    // 网站简介
    private String description;

    // Logo 对象键或外部地址
    private String logo;

    // Logo 预览地址，文件已删除时为空
    private String logoUrl;

    // 分组 ID，空表示未分组
    private Long groupId;

    // 组内显示顺序
    private Integer orderNum;

    // 显示状态，0 隐藏，1 显示
    private Integer isVisible;

    // 审核状态，0 待审核，1 已通过
    private Integer status;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
