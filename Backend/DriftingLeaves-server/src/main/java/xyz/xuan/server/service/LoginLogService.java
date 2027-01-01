package xyz.xuan.server.service;

import com.baomidou.mybatisplus.spring.service.IService;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.LoginLogQueryDTO;
import xyz.xuan.pojo.entity.LoginLog;
import xyz.xuan.pojo.enums.LoginEntryEnum;
import xyz.xuan.pojo.enums.LoginMethodEnum;
import xyz.xuan.pojo.vo.admin.LoginLogVO;

import java.time.LocalDateTime;

/**
 * 登录日志服务
 */
public interface LoginLogService extends IService<LoginLog> {

    /**
     * 按事件时间分页筛选登录日志
     *
     * @param loginLogQueryDTO 分页和筛选条件
     * @return 登录日志分页结果
     */
    PageResult<LoginLogVO> getLoginLogPage(LoginLogQueryDTO loginLogQueryDTO);

    /**
     * 读取登录日志详情
     *
     * @param loginLogId 登录日志 ID
     * @return 登录日志详情
     */
    LoginLogVO getLoginLogDetail(Long loginLogId);

    /**
     * 清理一批超过保留期限的登录日志
     *
     * @param cutoff    截止时间，不包含
     * @param batchSize 单批清理上限
     * @return 实际删除条数
     */
    int deleteExpiredLoginLogs(LocalDateTime cutoff, int batchSize);

    /**
     * 采集登录入口和客户端信息
     *
     * @param loginEntry  登录入口
     * @param loginMethod 登录方式
     * @return 待记录认证结果的登录日志
     */
    LoginLog createLoginLog(LoginEntryEnum loginEntry, LoginMethodEnum loginMethod);
}
