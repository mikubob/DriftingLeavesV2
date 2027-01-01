package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台访客列表项
 */
@Data
public class VisitorVO {

    // 访客 ID
    private Long id;

    // 首次访问时间
    private LocalDateTime firstVisitTime;

    // 最近访问时间
    private LocalDateTime lastVisitTime;
}
