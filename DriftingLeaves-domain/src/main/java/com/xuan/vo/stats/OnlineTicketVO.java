package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

/**
 * 返回建立在线连接所需的一次性票据和有效期。
 */
@Data
@AllArgsConstructor
public class OnlineTicketVO {

    /**
     * 一次性票据
     */
    @ToString.Exclude
    private String ticket;

    /**
     * 有效期，单位为秒
     */
    private int expiresIn;
}
