package xyz.xuan.pojo.dto.admin;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 新增或覆盖 IP 封禁规则
 */
@Data
public class IpBlockDTO {

    // 单个 IPv4 或 IPv6 地址
    @NotBlank
    @Size(max = 45)
    private String ip;

    // 封禁原因，可为空
    @Size(max = 255)
    private String reason;

    // 到期时间，空表示永久封禁
    @Future
    private LocalDateTime expireTime;
}
