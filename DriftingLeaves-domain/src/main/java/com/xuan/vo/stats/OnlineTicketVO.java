package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * <p>
 * 在线票据视图类 - 返回建立在线连接所需的一次性票据和有效期。
 * </p>
 */
@Data
@AllArgsConstructor
public class OnlineTicketVO {

    /**
     * 一次性票据
     */
    private String ticket;

    /**
     * 有效期，单位为秒
     */
    private int expiresIn;
}
