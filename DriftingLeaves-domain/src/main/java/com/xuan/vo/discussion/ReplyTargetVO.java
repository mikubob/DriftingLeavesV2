package com.xuan.vo.discussion;

import lombok.Data;

/**
 * 直接回复的对象，正文只取前 120 字。
 */
@Data
public class ReplyTargetVO {

    /**
     * 被回复人的昵称
     */
    private String nickname;

    /**
     * 被回复内容的前 120 字
     */
    private String content;
}
