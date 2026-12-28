package com.xuan.vo.discussion;

import com.xuan.vo.PublicUserVO;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台评论和留言共有的审核信息，公开页码无法定位时留空。
 */
@Data
public class ReviewVO {

    /**
     * 直接回复的目标 ID，根节点为空
     */
    private Long parentId;

    /**
     * 所属对话的根节点 ID，根节点返回自身 ID
     */
    private Long rootParentId;

    /**
     * 可在公开页面定位的页码，无法定位时为空
     */
    private Integer page;

    /**
     * 发言人的公开资料
     */
    private PublicUserVO author;

    /**
     * 评论或留言原文
     */
    private String content;

    /**
     * 审核状态，0 待审核，1 通过，2 驳回
     */
    private Integer status;

    /**
     * 当前记录是否已有回复
     */
    private boolean hasChildren;

    /**
     * 直接回复的对象摘要，根节点为空
     */
    private ReplyTargetVO replyTarget;

    /**
     * 发言人是否有文章发布权限
     */
    private boolean siteAuthor;

    /**
     * 发言人是否同时拥有全站后台入口和对应的全站审核权限
     */
    private boolean siteAdmin;

    /**
     * 发言时记录的 IP 归属地，未知时可为空
     */
    private String location;

    /**
     * 发言设备的操作系统，未识别时可为空
     */
    private String userAgentOs;

    /**
     * 发言使用的浏览器，未识别时可为空
     */
    private String userAgentBrowser;

    /**
     * 发言时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;
}
