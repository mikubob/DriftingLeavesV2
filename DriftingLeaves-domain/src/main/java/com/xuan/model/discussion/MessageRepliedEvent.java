package com.xuan.model.discussion;

import lombok.Getter;

import java.util.List;

/**
 * 留言回复新建或审核通过，仅传递 ID，投递前重新核对父链和订阅。
 */
@Getter
public final class MessageRepliedEvent {

    /** 本次实际通过的回复 ID，不含根留言。 */
    private final List<Long> replyIds;

    /**
     * 固定提交后需要核对的回复清单。
     *
     * @param replyIds 至少一条本次通过的回复 ID
     */
    public MessageRepliedEvent(List<Long> replyIds) {
        this.replyIds = List.copyOf(replyIds);
    }
}
