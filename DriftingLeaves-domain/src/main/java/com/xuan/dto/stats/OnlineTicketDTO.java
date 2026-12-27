package com.xuan.dto.stats;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 在线票据申请参数类 - 标识发起连接的站点、页面和浏览器。
 * </p>
 */
@Data
public class OnlineTicketDTO {

    /**
     * 公开站点编码
     */
    @NotBlank
    @Pattern(regexp = "home|blog|cv")
    private String siteCode;

    /**
     * 访客统计指纹，不用于认证
     */
    @NotBlank
    @Pattern(regexp = "[A-Za-z0-9-]{16,150}")
    private String fingerprint;

    /**
     * 当前站内绝对路径
     */
    @NotBlank
    @Size(max = 2048)
    private String pagePath;

    /**
     * 三站共享的匿名浏览器标识
     */
    @Pattern(regexp = "[0-9a-f]{32}")
    private String browserId;

    /**
     * 拒绝请求体中未声明的字段。
     *
     * @param field 字段名
     * @param value 字段值
     */
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
        throw new IllegalArgumentException("不支持该字段");
    }
}
