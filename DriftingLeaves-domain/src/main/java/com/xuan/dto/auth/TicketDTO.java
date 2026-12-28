package com.xuan.dto.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

/**
 * 网页回调后只提交一次性票据。
 */
@Getter
@Setter
public class TicketDTO {

    /**
     * 交换登录会话或绑定结果的一次性票据
     */
    @NotNull
    @Pattern(regexp = "[a-f0-9]{64}")
    private String ticket;
}
