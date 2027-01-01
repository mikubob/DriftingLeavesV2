package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.common.utils.OriginUtils;
import xyz.xuan.pojo.dto.PageViewDTO;
import xyz.xuan.pojo.entity.PageView;
import xyz.xuan.server.mapper.PageViewMapper;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.PageViewService;
import xyz.xuan.server.service.VisitorService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 页面访问记录服务实现
 */
@Service("pageViewService")
@RequiredArgsConstructor
public class PageViewServiceImpl extends ServiceImpl<PageViewMapper, PageView> implements PageViewService {

    private final VisitorService visitorService;
    private final WebsiteProperties websiteProperties;
    private final HttpServletRequest request;
    private final Clock clock;

    /**
     * 更新访客并新增访问明细，只关联本次请求的博客登录身份
     *
     * @param pageViewDTO 页面访问参数
     * @param articleId   服务端确认的文章 ID，普通页面为空
     */
    @Override
    @Transactional
    public void recordPageView(PageViewDTO pageViewDTO, Long articleId) {
        // 同源文章详情 GET 可不带 Origin，普通页面上报始终校验来源。
        String origin = request.getHeader("Origin");
        if (articleId == null || origin != null) {
            boolean originMatched = OriginUtils.matches(websiteProperties.getSiteUrl(pageViewDTO.getSite()), origin);
            if (!originMatched) {
                throw new BusinessException(403, "访问来源与站点不符");
            }
        }

        String clientIp = IpUtils.getClientIp(request);
        LocalDateTime viewTime = LocalDateTime.now(clock);
        Long visitorId = visitorService.recordVisit(pageViewDTO, clientIp, viewTime);

        AddressUtils.Region region = AddressUtils.getRegion(IpUtils.toBytes(clientIp));
        BrowserUtils.ClientInfo clientInfo = BrowserUtils.parseClientInfo(request);
        PageView pageView = BeanUtil.copyProperties(pageViewDTO, PageView.class);
        pageView.setVisitorId(visitorId);
        pageView.setArticleId(articleId);
        pageView.setViewTime(viewTime);
        pageView.setUserId(Convert.toLong(StpUtil.getLoginIdDefaultNull()));
        pageView.setCountry(region.getCountry());
        pageView.setProvince(region.getProvince());
        pageView.setCity(region.getCity());
        pageView.setBrowser(clientInfo.getBrowser());
        pageView.setDeviceType(clientInfo.getDeviceType());

        boolean saved = save(pageView);
        if (!saved) {
            throw new BusinessException(500, "访问记录保存失败");
        }
    }
}
