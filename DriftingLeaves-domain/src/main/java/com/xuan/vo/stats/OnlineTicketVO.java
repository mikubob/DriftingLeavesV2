package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 在线连接入场票据。
 */
@Data
@AllArgsConstructor
public class OnlineTicketVO {

    /** 一次性票据。 */
    private String ticket;

    /** 有效期，单位为秒。 */
    private int expiresIn;
}
