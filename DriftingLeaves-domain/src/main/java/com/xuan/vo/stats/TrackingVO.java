package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * <p>
 * 浏览采集结果视图类 - 标明本次访问是否已写入浏览明细。
 * </p>
 */
@Data
@AllArgsConstructor
public class TrackingVO {

    /**
     * 是否已保存浏览明细
     */
    private boolean recorded;
}
