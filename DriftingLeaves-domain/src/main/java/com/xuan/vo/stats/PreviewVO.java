package com.xuan.vo.stats;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 待审队列预览，私密留言不带正文。
 */
@Data
public class PreviewVO {

    /**
     * 待审核的评论或留言 ID
     */
    private Long id;

    /**
     * 提交审核内容的时间
     */
    private LocalDateTime createTime;

    /**
     * 发言人昵称
     */
    private String nickname;

    /**
     * 发言人头像地址，未设置时为空
     */
    private String avatar;

    /**
     * 最多 180 字的内容摘要，私密留言为空
     */
    private String preview;

    /**
     * 是否为私密留言
     */
    private boolean secret;
}
