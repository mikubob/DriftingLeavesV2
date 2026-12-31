package xyz.xuan.pojo.vo.admin;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 生效中的 IP 封禁规则
 */
@Data
public class IpBlockVO {

    // 规范化的 IPv4 或 IPv6 地址
    private String ip;

    // 封禁原因，可为空
    private String reason;

    // 到期时间，空表示永久封禁
    private LocalDateTime expireTime;

    // 创建时间
    private LocalDateTime createTime;

    // 更新时间
    private LocalDateTime updateTime;
}
