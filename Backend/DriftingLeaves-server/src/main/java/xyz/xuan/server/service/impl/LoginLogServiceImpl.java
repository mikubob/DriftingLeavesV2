package xyz.xuan.server.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.utils.AddressUtils;
import xyz.xuan.pojo.dto.admin.LoginLogQueryDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;
import xyz.xuan.pojo.vo.admin.LoginLogVO;
import xyz.xuan.server.mapper.LoginLogMapper;
import xyz.xuan.server.service.LoginLogService;
import xyz.xuan.server.utils.BrowserUtils;
import xyz.xuan.server.utils.IpUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 登录日志服务实现
 */
@Service("loginLogService")
@RequiredArgsConstructor
public class LoginLogServiceImpl extends ServiceImpl<LoginLogMapper, LoginLog> implements LoginLogService {

    private final LoginLogMapper loginLogMapper;
    private final HttpServletRequest request;
    private final Clock clock;

    /**
     * 按登录时间和 ID 倒序分页，保留事件发生时的审计字段
     *
     * @param loginLogQueryDTO 分页和筛选条件
     * @return 登录日志分页结果
     */
    @Override
    public PageResult<LoginLogVO> getLoginLogPage(LoginLogQueryDTO loginLogQueryDTO) {
        Long userId = loginLogQueryDTO.getUserId();
        Integer success = loginLogQueryDTO.getSuccess();
        String loginEntry = loginLogQueryDTO.getLoginEntry();
        String loginMethod = loginLogQueryDTO.getLoginMethod();
        Page<LoginLog> page = new Page<>(loginLogQueryDTO.getPageNum(), loginLogQueryDTO.getPageSize());
        lambdaQuery()
                .ge(LoginLog::getLoginTime, loginLogQueryDTO.getStartTime())
                .lt(LoginLog::getLoginTime, loginLogQueryDTO.getEndTime())
                .eq(userId != null, LoginLog::getUserId, userId)
                .eq(success != null, LoginLog::getSuccess, success)
                .eq(StrUtil.isNotBlank(loginEntry), LoginLog::getLoginEntry, loginEntry)
                .eq(StrUtil.isNotBlank(loginMethod), LoginLog::getLoginMethod, loginMethod)
                .orderByDesc(LoginLog::getLoginTime, LoginLog::getId)
                .page(page);
        List<LoginLogVO> rows = BeanUtil.copyToList(page.getRecords(), LoginLogVO.class);
        return new PageResult<>(page.getTotal(), rows);
    }

    /**
     * 按 ID 查询单条登录日志
     *
     * @param loginLogId 登录日志 ID
     * @return 登录日志详情
     * @throws BusinessException 登录日志不存在
     */
    @Override
    public LoginLogVO getLoginLogDetail(Long loginLogId) {
        LoginLog loginLog = getById(loginLogId);
        if (loginLog == null) {
            throw new BusinessException(404, "登录日志不存在");
        }
        return BeanUtil.copyProperties(loginLog, LoginLogVO.class);
    }

    /**
     * 按事件时间从早到晚清理一批登录日志
     *
     * @param cutoff    截止时间，不包含
     * @param batchSize 单批清理上限
     * @return 实际删除条数
     */
    @Override
    public int deleteExpiredLoginLogs(LocalDateTime cutoff, int batchSize) {
        List<Long> loginLogIds = lambdaQuery()
                .select(LoginLog::getId)
                .lt(LoginLog::getLoginTime, cutoff)
                .orderByAsc(LoginLog::getLoginTime, LoginLog::getId)
                .last("LIMIT " + batchSize)
                .list()
                .stream()
                .map(LoginLog::getId)
                .toList();
        if (loginLogIds.isEmpty()) {
            return 0;
        }
        return loginLogMapper.deleteByIds(loginLogIds);
    }

    /**
     * 根据登录入口和客户端信息创建登录日志
     *
     * @param loginEntry  登录入口
     * @param loginMethod 登录方式，分为用户名、邮箱和第三方平台
     * @return 待记录认证结果的登录日志
     */
    @Override
    public LoginLog createLoginLog(LoginEntryEnum loginEntry, LoginMethodEnum loginMethod) {
        String clientIp = IpUtils.getClientIp(request);
        BrowserUtils.ClientInfo clientInfo = BrowserUtils.parseClientInfo(request);
        return LoginLog.builder()
                .loginEntry(loginEntry.name())
                .loginMethod(loginMethod.name())
                .ipAddress(clientIp)
                .region(AddressUtils.getRegion(IpUtils.toBytes(clientIp)).displayName())
                .browser(clientInfo.getBrowser())
                .deviceType(clientInfo.getDeviceType())
                .loginTime(LocalDateTime.now(clock))
                .build();
    }
}
