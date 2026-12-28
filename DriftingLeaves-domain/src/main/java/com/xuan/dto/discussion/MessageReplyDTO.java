package com.xuan.dto.discussion;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 后台回复留言，身份和私密范围由服务端确定。
 */
@Data
public class MessageReplyDTO {

    /**
     * 管理员提交的回复原文
     */
    @NotBlank
    private String content;

    /**
     * 正文格式，0 纯文本，1 Markdown
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer contentFormat;

    /**
     * 是否接收回复通知，0 否，1 是
     */
    @NotNull
    @Min(0)
    @Max(1)
    private Integer notifyReply;

    /**
     * 先去掉首尾空白再校验正文长度。
     *
     * @param content 原始正文
     */
    public void setContent(String content) {
        this.content = content == null ? null : content.strip();
        if (this.content != null && this.content.codePointCount(0, this.content.length()) > 2000) {
            throw new IllegalArgumentException("留言不能超过 2000 字");
        }
    }
}
