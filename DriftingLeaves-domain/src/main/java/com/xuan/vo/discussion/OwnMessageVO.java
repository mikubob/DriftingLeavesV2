package com.xuan.vo.discussion;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台留言详情，保留通知选择和私密标记。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OwnMessageVO extends ReviewVO {

    /**
     * 留言 ID
     */
    private Long messageId;

    /**
     * 当前登录账号是否为发言人
     */
    private Boolean isOwn;

    /**
     * 正文格式，0 纯文本，1 Markdown
     */
    private Integer contentFormat;

    /**
     * 经过安全过滤的展示正文
     */
    private String htmlContent;

    /**
     * 私密状态，0 公开，1 悄悄话
     */
    private Integer isSecret;

    /**
     * 是否接收回复通知，0 否，1 是
     */
    private Integer notifyReply;
}
