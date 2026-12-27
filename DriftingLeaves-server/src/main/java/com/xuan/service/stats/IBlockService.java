package com.xuan.service.stats;

import com.baomidou.mybatisplus.spring.service.IService;
import com.xuan.entity.stats.BlogVisitor;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 站点访问限制服务接口。
 */
public interface IBlockService extends IService<BlogVisitor> {

    /**
     * 核实客户端 IP 是否允许发起请求或握手。
     *
     * @param request 当前请求
     */
    void check(HttpServletRequest request);

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param request 当前请求
     */
    void notFound(HttpServletRequest request);
}
