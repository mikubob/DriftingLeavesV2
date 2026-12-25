package com.xuan.vo.stats;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 页面浏览采集结果。
 */
@Data
@AllArgsConstructor
public class TrackingVO {

    /** 是否已保存浏览明细。 */
    private boolean recorded;
}
