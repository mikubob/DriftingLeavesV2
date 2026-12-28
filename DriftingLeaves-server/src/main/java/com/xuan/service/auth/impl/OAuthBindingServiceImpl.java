package com.xuan.service.auth.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xuan.annotation.OperationLog;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.OAuthMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.authorization.LoginMethodGuard;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.service.auth.IOAuthBindingService;
import com.xuan.vo.auth.BindingVO;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 处理第三方身份关联，写事务不包含平台请求和票据兑换。
 */
@Service
@RequiredArgsConstructor
public class OAuthBindingServiceImpl implements IOAuthBindingService {

    private final OAuthMapper oAuthMapper;
    private final UserMapper userMapper;
    private final SaTokenGrantCache saTokenGrantCache;
    private final LoginMethodGuard loginMethodGuard;
    private final Clock databaseClock;

    /**
     * 按平台和稳定标识定位唯一绑定。
     *
     * @param source 平台编码
     * @param uuid 已验证的平台用户标识
     * @return 当前绑定，未绑定时为空
     */
    @Override
    public SysUserOAuth findIdentity(String source, String uuid) {
        return oAuthMapper.selectOne(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getSource, source)
                .eq(SysUserOAuth::getUuid, uuid));
    }

    /**
     * 只读取当前账号对外展示的绑定字段。
     *
     * @param userId 当前账号 ID
     * @return 按平台排序的绑定摘要
     */
    @Override
    public List<BindingVO> listBindings(long userId) {
        return oAuthMapper.selectList(new LambdaQueryWrapper<SysUserOAuth>()
                        .select(SysUserOAuth::getSource, SysUserOAuth::getCreateTime)
                        .eq(SysUserOAuth::getUserId, userId)
                        .orderByAsc(SysUserOAuth::getSource))
                .stream()
                .map(binding -> new BindingVO(binding.getSource(), binding.getCreateTime()))
                .toList();
    }

    /**
     * 已验证原会话后才写入，同一身份重复提交保留原绑定时间。
     *
     * @param userId 发起绑定的账号 ID
     * @param source 平台编码
     * @param uuid 平台用户标识
     * @return 新建或已存在的绑定摘要
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @OperationLog(value = OperationType.GRANT, target = "me:oauth", targetId = "#operatorId")
    public BindingVO bindPlatform(long userId, String source, String uuid) {
        // 1. 已占用的身份不能挪给另一账号。
        SysUserOAuth binding = findIdentity(source, uuid);
        if (binding != null) {
            return requireOwner(binding, userId);
        }

        // 2. 两个唯一键都可能冲突。读已提交下复查，只接受同人同身份。
        binding = SysUserOAuth.builder().userId(userId).source(source).uuid(uuid).build();
        try {
            oAuthMapper.insert(binding);
        } catch (DuplicateKeyException ex) {
            return requireOwner(findIdentity(source, uuid), userId);
        }

        // 3. 只有新增成功才更新账号时间。删号先提交时，绑定也要回滚。
        updateAccountTime(userId);
        return new BindingVO(source, binding.getCreateTime());
    }

    /**
     * 同一平台身份只能由原账号重复绑定。
     *
     * @param binding 按平台身份查到的记录
     * @param userId 本次申请账号
     * @return 已存在的本人绑定摘要
     */
    private BindingVO requireOwner(SysUserOAuth binding, long userId) {
        if (binding == null || binding.getUserId() != userId) {
            throw AuthException.bindingConflict();
        }
        return new BindingVO(binding.getSource(), binding.getCreateTime());
    }

    /**
     * 按原绑定主键删除，不能移除同平台后来换绑的新身份。
     *
     * @param userId 本人账号 ID
     * @param source 待解除的平台
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void unbindPlatform(long userId, String source) {
        // 1. 先查原绑定，未绑定不能刷新账号时间或撤销会话。
        SysUserOAuth binding = oAuthMapper.selectOne(new LambdaQueryWrapper<SysUserOAuth>()
                .eq(SysUserOAuth::getUserId, userId)
                .eq(SysUserOAuth::getSource, source));
        if (binding == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到绑定");
        }

        // 2. 只删原绑定。成功后再把登录方式变化记入账号更新时间。
        if (oAuthMapper.deleteById(binding.getOauthId()) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "绑定已解除");
        }
        updateAccountTime(userId);

        // 3. 在两项写入后检查剩余方式。此时并发清密若已提交，就不能再靠旧密码兜底。
        loginMethodGuard.checkRemainingMethods(userId);
        saTokenGrantCache.revokeAfterCommit(List.of(userId));
    }

    /**
     * 绑定属于账号资料，新增或移除时同步维护本人资料的更新时间。
     *
     * @param userId 仍须启用的账号 ID
     */
    private void updateAccountTime(long userId) {
        LocalDateTime now = LocalDateTime.now(databaseClock).truncatedTo(ChronoUnit.MILLIS);
        int changed = userMapper.update(new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .eq(SysUser::getStatus, 1)
                .set(SysUser::getUpdateTime, now));
        if (changed == 0 && !userMapper.exists(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUserId, userId)
                .eq(SysUser::getStatus, 1))) {
            throw AuthException.accountChanged();
        }
    }
}
