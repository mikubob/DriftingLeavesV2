package com.xuan.vo.site;

import com.fasterxml.jackson.annotation.JsonFormat;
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
    @JsonFormat(shape = JsonFormat.Shape.STRING)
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
     * 展示状态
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
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        private Long userId;

        /**
         * 申请人昵称
         */
        private String nickname;
    }
}
