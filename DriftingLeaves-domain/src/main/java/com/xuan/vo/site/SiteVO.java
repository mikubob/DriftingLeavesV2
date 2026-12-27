package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * <p>
 * 站点资料视图类 - 汇总当前站点的公开设置、站长名片和社交链接。
 * </p>
 */
@Data
@AllArgsConstructor
public class SiteVO {

    /**
     * 公开站点设置，简历站或未公开时为空
     */
    private Settings site;

    /**
     * 站长名片，未设置时为空
     */
    private ProfileVO profile;

    /**
     * 已启用的社交链接
     */
    private List<PublicSocialVO> socials;

    /**
     * <p>
     * 站点设置视图类 - 仅接收允许公开的站点字段，忽略配置中的其他键。
     * </p>
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Settings {

        /**
         * 站点标题
         */
        private String title;

        /**
         * 站点描述
         */
        private String description;

        /**
         * ICP 备案号
         */
        private String icp;

        /**
         * 公安备案号
         */
        private String publicSecurityRecord;

        /**
         * 建站日期
         */
        private String startDate;
    }
}
