package xyz.xuan.pojo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 访客
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Visitor {

    // 浏览器标识采用带短横线的小写 UUID
    public static final String VISITOR_KEY_PATTERN = "[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}";

    // 访客 ID
    private Long id;

    // 浏览器持久化的随机 UUID
    private String visitorKey;

    // 最近一次访问的客户端 IP，按标准格式保存
    private String lastIp;

    // 首次访问时间
    private LocalDateTime firstVisitTime;

    // 最近访问时间
    private LocalDateTime lastVisitTime;
}
