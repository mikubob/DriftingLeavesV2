package com.xuan.service.stats;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.PageViewQueryDTO;
import com.xuan.dto.VisitorBlockDTO;
import com.xuan.dto.VisitorQueryDTO;
import com.xuan.vo.stats.ViewVO;
import com.xuan.vo.stats.VisitorVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
 * 访客与浏览记录管理、封禁和未匹配路径统计。
 */
public interface IVisitorService {

    /**
     * 按全站查询权限分页读取访客。
     *
     * @param visitorQueryDTO 访客筛选和分页参数
     * @return 最新访问在前，无匹配时返回空页
     */
    Page<VisitorVO> pageVisitors(VisitorQueryDTO visitorQueryDTO);

    /**
     * 只删除未封禁或封禁已到期的访客。仍有有效封禁时整批拒绝，删除成功后保留浏览明细。
     *
     * @param visitorIds 互不重复的访客 ID 列表
     */
    void batchDeleteVisitors(List<Long> visitorIds);

    /**
     * 按全站查询权限分页读取浏览明细。
     *
     * @param pageViewQueryDTO 浏览明细筛选和分页参数
     * @return 最新访问在前，无匹配时返回空页
     */
    IPage<ViewVO> pageViews(PageViewQueryDTO pageViewQueryDTO);

    /**
     * 删除整批浏览明细，不扣减文章阅读量。
     *
     * @param pageViewIds 互不重复的浏览明细 ID 列表
     */
    void batchDeletePageViews(List<Long> pageViewIds);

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
     * @param ip 容器识别的客户端地址
     */
    void checkAutomaticBlock(String ip);

    /**
     * 检查手动封禁，只用于公开站点请求及握手。
     *
     * @param ip 容器识别的客户端地址
     */
    void checkBlockedAddress(String ip);

    /**
     * 记录未匹配业务接口的请求，文章不可见等业务结果不计入。
     *
     * @param ip 容器识别的客户端地址
     */
    void recordMissingPath(String ip);
}
