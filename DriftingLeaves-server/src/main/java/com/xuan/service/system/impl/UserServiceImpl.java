package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.system.UserCreateDTO;
import com.xuan.dto.system.UserPatchDTO;
import com.xuan.dto.system.UserQueryDTO;
import com.xuan.entity.article.BlogArticleLike;
import com.xuan.entity.site.BlogFriendLink;
import com.xuan.entity.stats.BlogPageView;
import com.xuan.entity.subscription.BlogRssSubscription;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.entity.system.SysRole;
import com.xuan.entity.system.SysUser;
import com.xuan.entity.system.SysUserOAuth;
import com.xuan.entity.system.SysUserRole;
import com.xuan.mapper.article.ArticleLikeMapper;
import com.xuan.mapper.site.FriendLinkMapper;
import com.xuan.mapper.site.FriendLinkQuotaMapper;
import com.xuan.mapper.stats.PageViewMapper;
import com.xuan.mapper.subscription.SubscriptionMapper;
import com.xuan.mapper.system.OAuthMapper;
import com.xuan.mapper.system.OperationLogMapper;
import com.xuan.mapper.system.RoleMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.mapper.system.UserRoleMapper;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.password.PasswordHasher;
import com.xuan.service.auth.IAccountService;
import com.xuan.service.media.IFileService;
import com.xuan.service.system.IUserService;
import com.xuan.vo.system.UserRowVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 后台账号管理服务实现类。
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, SysUser> implements IUserService {

    private final UserRoleMapper userRoleMapper;
    private final OAuthMapper oauthMapper;
    private final ArticleLikeMapper articleLikeMapper;
    private final FriendLinkMapper friendLinkMapper;
    private final FriendLinkQuotaMapper friendLinkQuotaMapper;
    private final RoleMapper roleMapper;
    private final SubscriptionMapper subscriptionMapper;
    private final PageViewMapper pageViewMapper;
    private final OperationLogMapper operationLogMapper;
    private final AdminGuard adminGuard;
    private final SaTokenAuthorization saTokenAuthorization;
    private final SaTokenGrantCache saTokenGrantCache;
    private final PasswordHasher passwordHasher;
    private final IAccountService accountService;
    private final IFileService fileService;

    /**
     * 分页查询账号及已分配的角色。
     *
     * @param queryDTO 账号筛选和分页参数
     * @return 账号分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public Page<UserRowVO> pageUsers(UserQueryDTO queryDTO) {
        // 1. 把前端传来的 ID 转成整数再查，避免数据库比较大数字时丢失精度。
        Long id = queryDTO.getId() == null ? null : Long.valueOf(queryDTO.getId());
        Long roleId = queryDTO.getRoleId() == null ? null : Long.valueOf(queryDTO.getRoleId());

        // 2. 先按账号分页，避免一个人有多个角色时占用多行。
        Page<UserMapper.Profile> page = baseMapper.pageUsers(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()),
                id, queryDTO.getKeyword(), roleId, queryDTO.getStatus());

        // 3. 再查这一页账号的所有角色，包括筛选条件以外的角色。
        Page<UserRowVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(rows(page.getRecords()));
        return result;
    }

    /**
     * 新增账号，可同时分配角色。
     *
     * @param createDTO 新增账号参数
     * @return 新增的账号
     */
    @Override
    @Transactional
    public UserRowVO addUser(UserCreateDTO createDTO) {
        // 1. 提交 roleIds 就要有分配角色的权限，空数组也一样。
        if (createDTO.getRoleIds() != null) {
            saTokenAuthorization.dataScope("sys:user:create", "sys:user:assignRole");
        }

        // 2. 准备密码哈希，核对角色和头像。
        String hash = passwordHasher.hash(createDTO.getPassword());
        List<Long> ids = checkRoles(createDTO.getRoleIds());
        fileService.checkPublicImage(createDTO.getAvatar());

        // 3. 后台创建账号只分配这次选中的角色，不套用注册默认角色。
        SysUser user = SysUser.builder()
                .username(createDTO.getUsername())
                .passwordHash(hash)
                .nickname(createDTO.getNickname())
                .email(createDTO.getEmail())
                .avatar(createDTO.getAvatar())
                .intro(createDTO.getIntro())
                .status(Objects.requireNonNullElse(createDTO.getStatus(), 1))
                .build();
        save(user);

        // 4. 拿到新账号 ID 后再分配角色。任何一步失败，账号也不会留下。
        if (!ids.isEmpty()) {
            userRoleMapper.insertUserRoles(user.getUserId(), ids);
        }
        adminGuard.checkLastAdmin();
        return getUserById(user.getUserId());
    }

    /**
     * 修改账号资料、状态或分配角色。
     *
     * @param userId 目标账号 ID
     * @param patchDTO 本次提交的资料和角色
     * @return 修改后的账号
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserRowVO updateUser(Long userId, UserPatchDTO patchDTO) {
        // 1. 先看这次改了哪些字段，再检查对应权限。
        checkPatch(patchDTO);

        // 2. 只读取校验换绑、头像和状态变化所需的字段。
        SysUser original = getOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getEmail, SysUser::getAvatar, SysUser::getStatus)
                .eq(SysUser::getUserId, userId));
        if (original == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }

        // 3. 没传 roleIds 就保留原角色，传空数组则清空。只校验新提交且有变化的头像。
        boolean rolesChanged = patchDTO.getRoleIds() != null && replaceRoles(userId, patchDTO.getRoleIds());
        if (patchDTO.hasAvatar() && !Objects.equals(original.getAvatar(), patchDTO.getAvatar())) {
            fileService.checkPublicImage(patchDTO.getAvatar());
        }

        // 4. 头像和简介要区分“没传”和“传了 null”。前者保留，后者清空。
        if (patchDTO.getNickname() != null || patchDTO.hasAvatar() || patchDTO.hasIntro() || patchDTO.getStatus() != null) {
            int updated = baseMapper.update(new SysUser(), new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId)
                    .set(patchDTO.getNickname() != null, SysUser::getNickname, patchDTO.getNickname())
                    .set(patchDTO.hasAvatar(), SysUser::getAvatar, patchDTO.getAvatar())
                    .set(patchDTO.hasIntro(), SysUser::getIntro, patchDTO.getIntro())
                    .set(patchDTO.getStatus() != null, SysUser::getStatus, patchDTO.getStatus()));
            if (updated == 0) {
                requireUsers(List.of(userId));
            }
        }

        // 5. 先确认还有管理员。若这一步没通过，就不会白白用掉换绑码。
        adminGuard.checkLastAdmin();
        if (patchDTO.hasEmail()) {
            accountService.changeAdminEmail(original, patchDTO.getEmail(), patchDTO.getEmailCode());
        }

        // 6. 账号启停或有效角色变更后，等保存成功再注销。只改资料不影响登录。
        boolean statusChanged = patchDTO.getStatus() != null && !patchDTO.getStatus().equals(original.getStatus());
        if (statusChanged || (original.getStatus() == 1 && rolesChanged)) {
            saTokenGrantCache.revokeAfterCommit(List.of(userId));
        }
        return getUserById(userId);
    }

    /**
     * 批量启停账号。
     *
     * @param ids 账号 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateStatus(List<Long> ids, Integer status) {
        // 1. 核齐整批账号，跳过状态已经相同的账号，保留它们的更新时间和登录状态。
        List<Long> changed = requireUsers(ids).stream().filter(user -> !status.equals(user.getStatus()))
                .map(SysUser::getUserId).toList();
        if (!changed.isEmpty()) {
            int updated = baseMapper.update(SysUser.builder().status(status).build(),
                    new LambdaUpdateWrapper<SysUser>().in(SysUser::getUserId, changed));
            // 跳过原本就符合的记录时，也要确认整批目标仍然存在。
            if (updated < ids.size()) {
                requireUsers(ids);
            }
        }

        // 2. 按整批修改后的结果检查管理员，通过后才安排注销。
        adminGuard.checkLastAdmin();
        saTokenGrantCache.revokeAfterCommit(changed);
    }

    /**
     * 删除账号及其专属关联，保留浏览与操作历史。
     *
     * @param ids 账号 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteUsers(List<Long> ids) {
        // 1. 先确认整批账号都存在，避免删到一半才发现有人已被删除。
        requireUsers(ids);

        // 2. 有人名下还有内容就整批拒绝。回收站文章、待审核的评论和回复也算。
        if (baseMapper.hasOwnedContent(ids)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "账号仍有文章、文件、评论或留言");
        }

        // 3. 先解除角色关联并删除账号，再检查还剩谁能管理系统。检查失败会整批回滚。
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().in(SysUserRole::getUserId, ids));
        removeByIds(ids);
        adminGuard.checkLastAdmin();

        // 4. 清理账号自己的第三方绑定、点赞、订阅和友链申请次数。
        oauthMapper.delete(new LambdaQueryWrapper<SysUserOAuth>().in(SysUserOAuth::getUserId, ids));
        articleLikeMapper.delete(new LambdaQueryWrapper<BlogArticleLike>().in(BlogArticleLike::getUserId, ids));
        subscriptionMapper.delete(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getUserId, ids));
        friendLinkQuotaMapper.deleteByIds(ids);

        // 5. 保留已申请的友链，只清空申请人。
        friendLinkMapper.update(new LambdaUpdateWrapper<BlogFriendLink>()
                .in(BlogFriendLink::getApplicantId, ids).set(BlogFriendLink::getApplicantId, null));

        // 6. 浏览记录和操作日志继续保留，只清空其中的用户 ID。
        pageViewMapper.update(new LambdaUpdateWrapper<BlogPageView>()
                .in(BlogPageView::getUserId, ids).set(BlogPageView::getUserId, null));
        operationLogMapper.update(new LambdaUpdateWrapper<SysOperationLog>()
                .in(SysOperationLog::getUserId, ids).set(SysOperationLog::getUserId, null));

        // 7. 等删除提交成功，再让这些账号的所有设备退出登录。
        saTokenGrantCache.revokeAfterCommit(ids);
    }

    /**
     * 核对整批账号，缺少任一项就拒绝操作。
     *
     * @param ids 账号 ID 列表
     * @return 查到的账号及原状态
     */
    private List<SysUser> requireUsers(List<Long> ids) {
        List<SysUser> users = list(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getStatus).in(SysUser::getUserId, ids));
        if (users.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return users;
    }

    /**
     * 根据本次提交的字段检查账号修改权限。
     *
     * @param patchDTO 本次提交的资料和角色
     */
    private void checkPatch(UserPatchDTO patchDTO) {
        // 1. 传了 roleIds 就算分配角色，包括清空或重新提交原来的角色。
        boolean roles = patchDTO.getRoleIds() != null;
        if (!patchDTO.hasProfile() && !roles) {
            throw new IllegalArgumentException("请至少提交一项账号资料或角色");
        }

        // 2. 同时改资料和角色时，两项权限缺一不可。
        if (patchDTO.hasProfile() && roles) {
            saTokenAuthorization.dataScope("sys:user:update", "sys:user:assignRole");
        } else {
            saTokenAuthorization.dataScope(roles ? "sys:user:assignRole" : "sys:user:update");
        }

        // 3. 换绑码必须和新邮箱一起提交。
        if (patchDTO.getEmailCode() != null && !patchDTO.hasEmail()) {
            throw new IllegalArgumentException("请同时提交新邮箱");
        }
    }

    /**
     * 核对全部待分配角色。
     *
     * @param selected 新增或修改时提交的角色 ID
     * @return 按主键升序排列的启用角色 ID
     */
    private List<Long> checkRoles(List<Long> selected) {
        if (selected == null || selected.isEmpty()) {
            return List.of();
        }
        List<Long> ids = selected.stream().sorted().toList();
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .select(SysRole::getRoleId, SysRole::getStatus).in(SysRole::getRoleId, ids));
        if (roles.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "角色不存在");
        }
        if (roles.stream().anyMatch(role -> role.getStatus() != 1)) {
            throw new IllegalArgumentException("不能分配停用的角色");
        }
        return ids;
    }

    /**
     * 保存这次选中的角色，判断账号实际能用的角色是否有变化。
     *
     * @param userId 目标账号 ID
     * @param selected 完整的角色 ID 列表
     * @return 启用角色集合是否改变
     */
    private boolean replaceRoles(Long userId, List<Long> selected) {
        // 1. 两边都按角色 ID 排序，顺序不同但选项相同就不用改。
        List<Long> ids = checkRoles(selected);
        List<UserRowVO.Role> before = baseMapper.listUserRoles(List.of(userId));
        if (ids.equals(before.stream().map(UserRowVO.Role::getRoleId).toList())) {
            return false;
        }

        // 2. 用新列表替换旧关联。列表为空时，只删除旧关联。
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        if (!ids.isEmpty()) {
            userRoleMapper.insertUserRoles(userId, ids);
        }

        // 3. 判断是否需要重新登录时，只比较启用的角色。去掉停用角色不会改变权限。
        return !ids.equals(before.stream().filter(role -> role.getStatus() == 1).map(UserRowVO.Role::getRoleId).toList());
    }

    /**
     * 用列表相同的格式返回刚保存的账号，只查一条，不统计总数。
     *
     * @param userId 本次保存的账号 ID
     * @return 保存后的账号
     */
    private UserRowVO getUserById(Long userId) {
        Page<UserMapper.Profile> page = baseMapper.pageUsers(new Page<>(1, 1, false), userId, null, null, null);
        if (page.getRecords().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return rows(page.getRecords()).getFirst();
    }

    /**
     * 一次查出当前页账号的全部角色，按账号组装列表。
     *
     * @param profiles 当前页账号资料
     * @return 与查询顺序一致的账号列表
     */
    private List<UserRowVO> rows(List<UserMapper.Profile> profiles) {
        if (profiles.isEmpty()) {
            return List.of();
        }

        // 1. 一次查出整页账号的角色，按用户 ID 分组，避免每个账号单独查一次。
        List<Long> ids = profiles.stream().map(UserMapper.Profile::getUserId).toList();
        Map<Long, List<UserRowVO.Role>> roles = baseMapper.listUserRoles(ids).stream()
                .collect(Collectors.groupingBy(UserRowVO.Role::getUserId));

        // 2. 按原来的分页顺序填回角色。没有角色的账号也保留，角色列表返回空数组。
        return profiles.stream().map(user -> {
            UserRowVO row = new UserRowVO();
            row.setUserId(user.getUserId());
            row.setUsername(user.getUsername());
            row.setNickname(user.getNickname());
            row.setEmail(user.getEmail());
            row.setAvatar(user.getAvatar());
            row.setIntro(user.getIntro());
            row.setStatus(user.getStatus());
            row.setHasPassword(user.isHasPassword());
            row.setLastLoginIp(user.getLastLoginIp());
            row.setLastLoginLocation(user.getLastLoginLocation());
            row.setLastLoginTime(user.getLastLoginTime());
            row.setCreateTime(user.getCreateTime());
            row.setUpdateTime(user.getUpdateTime());
            row.setRoles(roles.getOrDefault(user.getUserId(), List.of()));
            row.setRoleIds(row.getRoles().stream().map(role -> role.getRoleId().toString()).toList());
            return row;
        }).toList();
    }
}
