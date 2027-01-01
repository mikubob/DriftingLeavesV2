package xyz.xuan.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 主留言的发表结果
 */
@Data
@AllArgsConstructor
public class GuestbookMessageResultVO {

    // 新主留言 ID
    private Long id;

    // 审核状态，0 待审核，1 已通过
    private Integer status;
}
