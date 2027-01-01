package xyz.xuan.pojo.vo.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 后台访客详情
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class VisitorDetailVO extends VisitorVO {

    // 浏览器持久化的随机 UUID
    private String visitorKey;

    // 最近访问的客户端 IP
    private String lastIp;
}
