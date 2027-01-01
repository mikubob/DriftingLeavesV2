package xyz.xuan.pojo.vo.admin;

import lombok.Data;

/**
 * 后台首页待审数，未获授权的项目不返回
 */
@Data
public class PendingReviewVO {

    // 未回收的待审文章数
    private Long articles;

    // 待审评论和回复数
    private Long comments;

    // 可审核的待审主留言数
    private Long messages;

    // 待审友链申请数
    private Long links;
}
