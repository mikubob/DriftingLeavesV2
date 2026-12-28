package com.xuan.vo.stats;

import lombok.Data;

/**
 * 按访客最近一次记录的省份归类。
 */
@Data
public class ProvinceVO {

    /**
     * 访客当前省份，未识别时保留空值分组
     */
    private String province;

    /**
     * 本省在区间内有访问记录的去重访客数
     */
    private Long visitorCount;
}
