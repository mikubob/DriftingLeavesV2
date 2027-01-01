package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 后台订阅的分站在线人数快照
 */
@Data
public class OnlineVisitorVO {

    // 博客在线人数
    private final int blog;

    // 个人首页在线人数
    private final int home;

    // 在线简历在线人数
    private final int cv;
}
