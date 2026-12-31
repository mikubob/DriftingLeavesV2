package xyz.xuan.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * IP 封禁规则
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class IpBlock extends BaseEntity {

    // 网络字节序的 IP 地址，IPv4 映射地址按 IPv4 存储
    @TableId(type = IdType.INPUT)
    private byte[] ipAddress;

    // 封禁原因，可为空
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String reason;

    // 到期时间，空表示永久封禁
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime expireTime;
}
