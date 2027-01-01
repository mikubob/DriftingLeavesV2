package xyz.xuan.pojo.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import xyz.xuan.pojo.entity.Visitor;
import xyz.xuan.pojo.enums.SiteEnum;

/**
 * 页面访问和在线心跳共用的访客标识
 */
@Data
public class VisitorDTO {

    // 本次访问的前台站点
    @NotNull
    private SiteEnum site;

    // 浏览器持久化的随机 UUID
    @NotNull
    @Pattern(regexp = Visitor.VISITOR_KEY_PATTERN)
    private String visitorKey;
}
