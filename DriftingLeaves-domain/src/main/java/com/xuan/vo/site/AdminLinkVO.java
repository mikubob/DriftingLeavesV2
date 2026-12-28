package com.xuan.vo.site;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台友链视图。
 */
@Data
public class AdminLinkVO {

    /**
     * 友链 ID
     */
    private Long linkId;

    /**
     * 友链名称
     */
    private String linkName;

    /**
     * 友站地址
     */
    private String url;

    /**
     * 公开头像
     */
    private String avatar;

    /**
     * 友站简介
     */
    private String description;

    /**
     * 排序值
     */
    private Integer sortOrder;

    /**
     * 友链状态，0 待审核，1 展示，2 驳回或下架
     */
    private Integer status;

    /**
     * 创建来源，换绑时保持不变
     */
    private String source;

    /**
     * 当前绑定账号，未绑定时为空
     */
    private Applicant applicant;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 最后更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 仅展示绑定账号的 ID 和昵称。
     */
    @Data
    public static class Applicant {

        /**
         * 已绑定的账号 ID
         */
        private Long userId;

        /**
         * 申请人昵称
         */
        private String nickname;
    }
}
