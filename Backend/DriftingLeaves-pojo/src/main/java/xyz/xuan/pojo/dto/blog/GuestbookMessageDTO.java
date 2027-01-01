package xyz.xuan.pojo.dto.blog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import xyz.xuan.pojo.dto.GuestbookMessageReplyDTO;

/**
 * 博客主留言表单
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GuestbookMessageDTO extends GuestbookMessageReplyDTO {

    // 是否私密，0 公开，1 私密
    @NotNull
    @Min(0)
    @Max(1)
    private Integer isPrivate;
}
