package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 批量审核通过友链申请
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FriendLinkReviewDTO extends BatchIdDTO {

    // 友链分组 ID，空表示未分组
    @Positive
    private Long groupId;
}
