package com.xuan.service.stats;

import com.xuan.dto.stats.OnlineTicketDTO;
import com.xuan.model.stats.OnlineConnection;
import com.xuan.model.stats.OnlineCounts;
import com.xuan.vo.stats.OnlineTicketVO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 三站在线统计服务接口。
 */
public interface IOnlineService {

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
    OnlineConnection join(String ticket, String origin, String token);

    /**
     * 复核原会话并延长在线时间。
     *
     * @param connection 已加入的连接
     * @param token 握手时的博客会话令牌，匿名连接无需校验
     */
    void ping(OnlineConnection connection, String token);

    /**
     * 移除断开的连接，同一浏览器的其他标签页继续在线。
     *
     * @param connection 已加入的连接
     */
    void leave(OnlineConnection connection);

    /**
     * 清理失效连接并统计所有实例的在线人数。
     *
     * @return 登录与匿名人数
     */
    OnlineCounts counts();
}
