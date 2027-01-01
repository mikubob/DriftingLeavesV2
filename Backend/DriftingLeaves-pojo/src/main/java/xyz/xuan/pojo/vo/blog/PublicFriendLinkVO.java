package xyz.xuan.pojo.vo.blog;

import lombok.Data;

/**
 * 博客公开友链
 */
@Data
public class PublicFriendLinkVO {

    // 友链 ID
    private Long id;

    // 网站名称
    private String name;

    // 网站地址
    private String url;

    // 网站简介
    private String description;

    // Logo 访问地址，文件已删除时为空
    private String logo;
}
