package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.PageQuery;
import xyz.xuan.pojo.dto.admin.IpBlockDTO;
import xyz.xuan.pojo.entity.IpBlock;
import xyz.xuan.pojo.vo.admin.IpBlockVO;
import xyz.xuan.server.mapper.IpBlockMapper;
import xyz.xuan.server.service.IpBlockService;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * IP 封禁规则服务实现
 */
@Service("ipBlockService")
@RequiredArgsConstructor
public class IpBlockServiceImpl extends ServiceImpl<IpBlockMapper, IpBlock> implements IpBlockService {

    private final IpBlockMapper ipBlockMapper;
    private final Clock clock;

    /**
     * 按更新时间倒序查询生效的封禁规则
     *
     * @param pageQuery 分页参数
     * @return 封禁规则分页结果，更新时间相同时按 IP 地址升序排列
     */
    @Override
    public PageResult<IpBlockVO> getIpBlockPage(PageQuery pageQuery) {
        Page<IpBlock> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        queryActiveBlocks()
                .orderByDesc(IpBlock::getUpdateTime)
                .orderByAsc(IpBlock::getIpAddress)
                .page(page);

        List<IpBlock> records = page.getRecords();
        List<IpBlockVO> rows = BeanUtil.copyToList(records, IpBlockVO.class);
        for (int index = 0; index < records.size(); index++) {
            byte[] address = records.get(index).getIpAddress();
            rows.get(index).setIp(IpUtils.fromBytes(address));
        }
        return new PageResult<>(page.getTotal(), rows);
    }

    /**
     * 按 IP 保存封禁原因和到期时间
     *
     * @param ipBlockDTO 封禁规则
     * @throws BusinessException IP 地址格式错误
     */
    @Override
    public void blockIp(IpBlockDTO ipBlockDTO) {
        IpBlock ipBlock = BeanUtil.copyProperties(ipBlockDTO, IpBlock.class);
        ipBlock.setIpAddress(IpUtils.toBytes(ipBlockDTO.getIp()));

        boolean blockExists = lambdaQuery()
                .eq(IpBlock::getIpAddress, ipBlock.getIpAddress())
                .exists();
        if (blockExists) {
            ipBlockMapper.updateById(ipBlock);
            return;
        }
        ipBlockMapper.insert(ipBlock);
    }

    /**
     * 解除 IP 封禁，忽略不存在的规则
     *
     * @param ip IPv4 或 IPv6 地址
     * @throws BusinessException IP 地址格式错误
     */
    @Override
    public void unblockIp(String ip) {
        byte[] address = IpUtils.toBytes(ip);
        lambdaUpdate()
                .eq(IpBlock::getIpAddress, address)
                .remove();
    }

    /**
     * 检查客户端 IP 是否被封禁，IPv4 映射地址按 IPv4 匹配
     *
     * @param ip 客户端 IP 地址
     * @return 是否命中封禁规则
     * @throws BusinessException IP 地址格式错误
     */
    @Override
    public boolean isIpBlocked(String ip) {
        byte[] address = IpUtils.toBytes(ip);
        return queryActiveBlocks()
                .eq(IpBlock::getIpAddress, address)
                .exists();
    }

    /**
     * 筛选永久封禁和未到期的限时封禁
     *
     * @return 当前生效的封禁规则查询条件
     */
    private LambdaQueryChainWrapper<IpBlock> queryActiveBlocks() {
        LocalDateTime now = LocalDateTime.now(clock);
        return lambdaQuery().and(condition -> condition
                .isNull(IpBlock::getExpireTime)
                .or()
                .gt(IpBlock::getExpireTime, now));
    }
}
