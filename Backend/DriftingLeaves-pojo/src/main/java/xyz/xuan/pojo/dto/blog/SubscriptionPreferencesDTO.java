package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 订阅通知偏好
 */
@Data
public class SubscriptionPreferencesDTO {

    // 新文章通知，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer notifyArticle;

    // 评论回复通知，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer notifyCommentReply;

    // 留言回复通知，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer notifyGuestbookReply;
}
