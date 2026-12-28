package com.xuan.model.stats;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * 每个标签页独立续期和下线，汇总时再按账号和浏览器去重。
 */
@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class OnlineConnection {

    /**
     * 本次连接的唯一标识
     */
    private UUID id;

    /**
     * 用于访客去重的浏览器标识摘要
     */
    @ToString.Exclude
    private String browser;

    /**
     * 博客账号 ID，匿名连接时为空
     */
    private Long userId;
}
