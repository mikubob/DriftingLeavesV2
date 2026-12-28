package com.xuan.service.stats;

import com.xuan.dto.stats.VisitorBlockDTO;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 站点访问限制服务接口。
 */
public interface IBlockService {

    /**
     * 按目标状态分别要求全站封禁或解封权限，整批生效。
     *
     * @param visitorBlockDTO 访客 ID、封禁状态和截止时刻
     */
    void batchBlockVisitors(VisitorBlockDTO visitorBlockDTO);

    /**
     * 校验博客或管理网页的来源后计入未知路由次数。
     *
     * @param request 网页上报请求，不使用登录身份
     */
    void reportMissingPath(HttpServletRequest request);

    /**
     * 检查自动封禁，适用于所有业务请求及握手。
     *
     * @param request 当前请求
     */
    void checkAutomaticBlock(HttpServletRequest request);

    /**
     * 检查手动封禁，只用于公开站点请求及握手。
     *
     * @param request 当前请求
     */
    void checkBlockedAddress(HttpServletRequest request);

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param request 当前请求
     */
    void recordMissingPath(HttpServletRequest request);
}
