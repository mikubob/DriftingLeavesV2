package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 互动功能开放设置
 */
@Data
public class SiteFeatureDTO {

    // 评论和回复，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer commentEnabled;

    // 留言和回复，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer guestbookEnabled;

    // 友链申请，1 开启，0 关闭
    @NotNull
    @Min(0)
    @Max(1)
    private Integer linkApplyEnabled;
}
