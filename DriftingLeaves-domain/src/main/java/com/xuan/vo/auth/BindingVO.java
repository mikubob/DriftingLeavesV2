package com.xuan.vo.auth;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 仅展示平台和绑定时间。
 */
@Data
@AllArgsConstructor
public class BindingVO {

    /**
     * 已绑定的第三方平台编码
     */
    private String source;

    /**
     * 本次绑定的创建时间
     */
    private LocalDateTime createTime;
}
