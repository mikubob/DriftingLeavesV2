package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.VisitorDTO;
import xyz.xuan.pojo.dto.admin.VisitorQueryDTO;
import xyz.xuan.pojo.entity.Visitor;
import xyz.xuan.pojo.vo.admin.VisitorDetailVO;
import xyz.xuan.pojo.vo.admin.VisitorVO;

import java.time.LocalDateTime;

/**
 * 访客服务
 */
public interface VisitorService extends IService<Visitor> {

    /**
     * 记录访客本次访问
     *
     * @param visitorDTO 站点和浏览器标识
     * @param clientIp   客户端 IP
     * @param visitTime  访问时间
     * @return 访客 ID
     */
    Long recordVisit(VisitorDTO visitorDTO, String clientIp, LocalDateTime visitTime);

    /**
     * 分页查询访客
     *
     * @param visitorQueryDTO 分页和筛选条件
     * @return 访客分页结果
     */
    PageResult<VisitorVO> getVisitorPage(VisitorQueryDTO visitorQueryDTO);

    /**
     * 查询访客详情
     *
     * @param id 访客 ID
     * @return 访客详情
     */
    VisitorDetailVO getVisitorDetail(Long id);
}
