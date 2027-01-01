package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 评论和留言审核设置
 */
@Data
public class SiteReviewDTO {

    // 评论和作者回复审核，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer commentReview;

    // 主留言审核，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer guestbookReview;
}
