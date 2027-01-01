package xyz.xuan.pojo.dto;

import cn.hutool.core.util.StrUtil;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 普通页面访问上报参数
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PageViewDTO extends VisitorDTO {

    // 每段主机名最多 63 个字符，首尾不能是短横线
    private static final String HOST_LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";

    // 访问上报和文章详情共用的来源主机名格式
    public static final String REFERRER_HOST_PATTERN = "(?i)" + HOST_LABEL + "(?:\\." + HOST_LABEL + "){0,126}";

    // 站内路径，排除域名、查询串和片段
    @NotNull
    @Size(max = 1024)
    @Pattern(regexp = "(?U)/(?!/)[^?#\\\\\\s\\p{Cntrl}]*")
    private String pagePath;

    // 来源主机名，直接访问时为空
    @Size(max = 253)
    @Pattern(regexp = REFERRER_HOST_PATTERN)
    private String referrerHost;

    /**
     * 直接访问时统一保存空值
     *
     * @param referrerHost 来源主机名
     */
    public void setReferrerHost(String referrerHost) {
        this.referrerHost = StrUtil.emptyToNull(StrUtil.trim(referrerHost));
    }
}
