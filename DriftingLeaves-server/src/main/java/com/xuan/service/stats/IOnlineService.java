package com.xuan.service.stats;

import com.xuan.dto.stats.OnlineTicketDTO;
import com.xuan.vo.stats.OnlineTicketVO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * 三站在线统计服务接口。
 */
public interface IOnlineService {

    /**
     * 连接心跳超时时间，单位为毫秒。
     */
    long HEARTBEAT_TIMEOUT = 75_000L;

    /**
     * 每个标签页独立续期和下线，汇总时再按账号和浏览器去重。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    class Connection {

        /**
         * 本次连接的唯一标识
         */
        private UUID id;

        /**
         * 用于访客去重的浏览器标识摘要
         */
        private String browser;

        /**
         * 博客账号 ID，匿名连接时为空
         */
        private Long userId;
    }

    /**
     * 已去重的登录人数和访客人数。
     */
    @Data
    @SuperBuilder
    @NoArgsConstructor
    @AllArgsConstructor
    class Counts {

        /**
         * 按账号去重后的登录人数
         */
        private int users;

        /**
         * 排除已登录浏览器后按浏览器去重的访客人数
         */
        private int guests;
    }

    /**
     * 签发 30 秒内有效的一次性票据。
     *
     * @param onlineTicketDTO 票据申请参数
     * @param request 当前请求
     * @return 票据和有效秒数
     */
    OnlineTicketVO issueOnlineTicket(OnlineTicketDTO onlineTicketDTO, HttpServletRequest request);

    /**
     * 核对握手来源和会话，原子消费有效票据。
     *
     * @param ticket 客户端 join 消息中的票据
     * @param origin 握手时核验的站点来源
     * @param token 握手时的博客会话令牌，匿名票据忽略该值
     * @return 本次连接的在线身份
     */
    Connection join(String ticket, String origin, String token);

    /**
     * 复核原会话并延长在线时间。
     *
     * @param connection 已加入的连接
     * @param token 握手时的博客会话令牌，匿名连接无需校验
     */
    void ping(Connection connection, String token);

    /**
     * 移除断开的连接，同一浏览器的其他标签页继续在线。
     *
     * @param connection 已加入的连接
     */
    void leave(Connection connection);

    /**
     * 清理失效连接并统计所有实例的在线人数。
     *
     * @return 登录与匿名人数
     */
    Counts counts();
}
