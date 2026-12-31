package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.IpBlockDTO;
import xyz.xuan.pojo.entity.IpBlock;
import xyz.xuan.pojo.vo.admin.IpBlockVO;

/**
 * IP 封禁规则服务
 */
public interface IpBlockService extends IService<IpBlock> {

    /**
     * 分页查询当前生效的封禁规则
     *
     * @param pageQuery 分页参数
     * @return 封禁规则分页结果
     */
    PageResult<IpBlockVO> getIpBlockPage(PageQuery pageQuery);

    /**
     * 新增或更新指定 IP 的封禁规则
     *
     * @param ipBlockDTO 封禁规则
     * @throws BusinessException IP 地址格式错误
     */
    void blockIp(IpBlockDTO ipBlockDTO);

    /**
     * 删除指定 IP 的封禁规则
     *
     * @param ip IPv4 或 IPv6 地址
     * @throws BusinessException IP 地址格式错误
     */
    void unblockIp(String ip);

    /**
     * 判断客户端 IP 是否被封禁
     *
     * @param ip 客户端 IP 地址
     * @return 是否命中生效中的规则
     * @throws BusinessException IP 地址格式错误
     */
    boolean isIpBlocked(String ip);
}
