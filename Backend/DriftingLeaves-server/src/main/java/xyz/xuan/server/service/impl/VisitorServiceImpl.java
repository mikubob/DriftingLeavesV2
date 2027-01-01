package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.OriginUtils;
import xyz.xuan.pojo.dto.VisitorDTO;
import xyz.xuan.pojo.dto.admin.VisitorQueryDTO;
import xyz.xuan.pojo.entity.Visitor;
import xyz.xuan.pojo.vo.admin.VisitorDetailVO;
import xyz.xuan.pojo.vo.admin.VisitorVO;
import xyz.xuan.server.mapper.VisitorMapper;
import xyz.xuan.server.properties.WebsiteProperties;
import xyz.xuan.server.service.VisitorService;

import java.net.URI;
import java.time.LocalDateTime;

/**
 * 访客服务实现
 */
@Service("visitorService")
@RequiredArgsConstructor
public class VisitorServiceImpl extends ServiceImpl<VisitorMapper, Visitor> implements VisitorService {

    private final VisitorMapper visitorMapper;
    private final WebsiteProperties websiteProperties;
    private final HttpServletRequest request;

    /**
     * 按浏览器标识合并各站访问，保留首次访问时间
     *
     * @param visitorDTO 站点和浏览器标识
     * @param clientIp   客户端 IP
     * @param visitTime  访问时间
     * @return 访客 ID
     */
    @Override
    public Long recordVisit(VisitorDTO visitorDTO, String clientIp, LocalDateTime visitTime) {
        URI siteUrl = websiteProperties.getSiteUrl(visitorDTO.getSite());
        boolean originMatched = OriginUtils.matches(siteUrl, request.getHeader("Origin"));
        if (!originMatched) {
            throw new BusinessException(403, "访问来源与站点不符");
        }
        Visitor visitor = Visitor.builder()
                .visitorKey(visitorDTO.getVisitorKey())
                .lastIp(clientIp)
                .firstVisitTime(visitTime)
                .lastVisitTime(visitTime)
                .build();
        visitorMapper.upsertVisitor(visitor);
        if (visitor.getId() == null) {
            throw new BusinessException(500, "访客保存失败");
        }
        return visitor.getId();
    }

    /**
     * 按访客 ID 和浏览器标识精确筛选，最近访问时间相同时按 ID 倒序
     *
     * @param visitorQueryDTO 分页和筛选条件
     * @return 访客分页结果
     */
    @Override
    public PageResult<VisitorVO> getVisitorPage(VisitorQueryDTO visitorQueryDTO) {
        Long visitorId = visitorQueryDTO.getVisitorId();
        String visitorKey = visitorQueryDTO.getVisitorKey();
        Page<Visitor> page = lambdaQuery()
                .select(Visitor::getId, Visitor::getFirstVisitTime, Visitor::getLastVisitTime)
                .eq(visitorId != null, Visitor::getId, visitorId)
                .eq(visitorKey != null, Visitor::getVisitorKey, visitorKey)
                .orderByDesc(Visitor::getLastVisitTime, Visitor::getId)
                .page(new Page<>(visitorQueryDTO.getPageNum(), visitorQueryDTO.getPageSize()));
        return new PageResult<>(page.getTotal(), BeanUtil.copyToList(page.getRecords(), VisitorVO.class));
    }

    /**
     * 读取访客标识、访问时间和最近访问 IP
     *
     * @param id 访客 ID
     * @return 访客详情
     */
    @Override
    public VisitorDetailVO getVisitorDetail(Long id) {
        Visitor visitor = getById(id);
        if (visitor == null) {
            throw new BusinessException(404, "访客不存在");
        }
        return BeanUtil.copyProperties(visitor, VisitorDetailVO.class);
    }
}
