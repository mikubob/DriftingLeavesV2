package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.TableName;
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
@TableName("visitor")
public class Visitor {

    // 访客 ID
    private Long id;

    // 浏览器持久化的随机 UUID
    private String visitorKey;

    // 服务端取得并规范化的最近访问 IP
    private String lastIp;

    // 首次访问时间
    private LocalDateTime firstVisitTime;

    // 最近访问时间
    private LocalDateTime lastVisitTime;
}
