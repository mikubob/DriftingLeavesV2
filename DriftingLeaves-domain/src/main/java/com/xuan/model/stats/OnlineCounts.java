package com.xuan.model.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 已去重的登录人数和访客人数。
 */
@Data
@AllArgsConstructor
public class OnlineCounts {

    /**
     * 按账号去重后的登录人数
     */
    private int users;

    /**
     * 排除已登录浏览器后按浏览器去重的访客人数
     */
    private int guests;
}
