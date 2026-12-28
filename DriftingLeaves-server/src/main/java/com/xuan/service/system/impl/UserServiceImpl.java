package com.xuan.service.system.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
public class UserServiceImpl implements IUserService {

    private final UserMapper userMapper;
    private final UserRoleMapper userRoleMapper;
    private final OAuthMapper oAuthMapper;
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
     * @param userQueryDTO 账号筛选和分页参数
     * @return 账号分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public Page<UserRowVO> pageUsers(UserQueryDTO userQueryDTO) {
        // 1. 把前端传来的 ID 转成整数再查，避免数据库比较大数字时丢失精度。
        Long userId = userQueryDTO.getId();
        Long roleId = userQueryDTO.getRoleId();

        // 2. 先按账号分页，避免一个人有多个角色时占用多行。
        Page<UserMapper.Profile> page = userMapper.pageUsers(
                new Page<>(userQueryDTO.getPage(), userQueryDTO.getPageSize()),
                userId, userQueryDTO.getKeyword(), roleId, userQueryDTO.getStatus());

        // 3. 再查这一页账号的所有角色，包括筛选条件以外的角色。
        Page<UserRowVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(buildUserRows(page.getRecords()));
        return result;
    }

    /**
     * 新增账号，可同时分配角色。
     *
     * @param userCreateDTO 新增账号参数
     * @return 新增的账号
     */
    @Override
    @Transactional
    public UserRowVO addUser(UserCreateDTO userCreateDTO) {
        // 1. 提交 roleIds 就要有分配角色的权限，空数组也一样。
        if (userCreateDTO.getRoleIds() != null) {
            saTokenAuthorization.dataScope("sys:user:create", "sys:user:assignRole");
        }

        // 2. 准备密码哈希，核对角色和头像。
        String hash = passwordHasher.hash(userCreateDTO.getPassword());
        List<Long> roleIds = checkRoles(userCreateDTO.getRoleIds());
        fileService.checkPublicImage(userCreateDTO.getAvatar());

        // 3. 后台创建账号只分配这次选中的角色，不套用注册默认角色。
        SysUser user = SysUser.builder()
                .username(userCreateDTO.getUsername())
                .passwordHash(hash)
                .nickname(userCreateDTO.getNickname())
                .email(userCreateDTO.getEmail())
                .avatar(userCreateDTO.getAvatar())
                .intro(userCreateDTO.getIntro())
                .status(Objects.requireNonNullElse(userCreateDTO.getStatus(), 1))
                .build();
        userMapper.insert(user);

        // 4. 拿到新账号 ID 后再分配角色。任何一步失败，账号也不会留下。
        if (!roleIds.isEmpty()) {
            userRoleMapper.insertUserRoles(user.getUserId(), roleIds);
        }
        adminGuard.checkLastAdmin();
        return getUserById(user.getUserId());
    }

    /**
     * 修改账号资料、状态或分配角色。
     *
     * @param userId 目标账号 ID
     * @param userPatchDTO 本次提交的资料和角色
     * @return 修改后的账号
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserRowVO updateUser(Long userId, UserPatchDTO userPatchDTO) {
        // 1. 先看这次改了哪些字段，再检查对应权限。
        checkUserPatch(userPatchDTO);

        // 2. 只读取校验换绑、头像和状态变化所需的字段。
        SysUser originalUser = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getEmail, SysUser::getAvatar, SysUser::getStatus)
                .eq(SysUser::getUserId, userId));
        if (originalUser == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }

        // 3. 没传 roleIds 就保留原角色，传空数组则清空。只校验新提交且有变化的头像。
        boolean rolesChanged = userPatchDTO.getRoleIds() != null && replaceRoles(userId, userPatchDTO.getRoleIds());
        if (userPatchDTO.hasAvatar() && !Objects.equals(originalUser.getAvatar(), userPatchDTO.getAvatar())) {
            fileService.checkPublicImage(userPatchDTO.getAvatar());
        }

        // 4. 头像和简介要区分“没传”和“传了 null”。前者保留，后者清空。
        if (userPatchDTO.getNickname() != null || userPatchDTO.hasAvatar()
                || userPatchDTO.hasIntro() || userPatchDTO.getStatus() != null) {
            int updated = userMapper.update(new SysUser(), new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getUserId, userId)
                    .set(userPatchDTO.getNickname() != null, SysUser::getNickname, userPatchDTO.getNickname())
                    .set(userPatchDTO.hasAvatar(), SysUser::getAvatar, userPatchDTO.getAvatar())
                    .set(userPatchDTO.hasIntro(), SysUser::getIntro, userPatchDTO.getIntro())
                    .set(userPatchDTO.getStatus() != null, SysUser::getStatus, userPatchDTO.getStatus()));
            if (updated == 0) {
                requireUsers(List.of(userId));
            }
        }

        // 5. 先确认还有管理员。若这一步没通过，就不会白白用掉换绑码。
        adminGuard.checkLastAdmin();
        if (userPatchDTO.hasEmail()) {
            accountService.changeAdminEmail(originalUser, userPatchDTO.getEmail(), userPatchDTO.getEmailCode());
        }

        // 6. 账号启停或有效角色变更后，等保存成功再注销。只改资料不影响登录。
        boolean statusChanged = userPatchDTO.getStatus() != null
                && !userPatchDTO.getStatus().equals(originalUser.getStatus());
        if (statusChanged || (originalUser.getStatus() == 1 && rolesChanged)) {
            saTokenGrantCache.revokeAfterCommit(List.of(userId));
        }
        return getUserById(userId);
    }

    /**
     * 批量启停账号。
     *
     * @param userIds 账号 ID 列表
     * @param status 目标状态，0 停用、1 启用
     */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateUserStatus(List<Long> userIds, Integer status) {
        // 1. 核齐整批账号，跳过状态已经相同的账号，保留它们的更新时间和登录状态。
        List<Long> changedUserIds = requireUsers(userIds).stream()
                .filter(user -> !status.equals(user.getStatus()))
                .map(SysUser::getUserId)
                .toList();
        if (!changedUserIds.isEmpty()) {
            int updated = userMapper.update(SysUser.builder()
                    .status(status)
                    .build(),
                    new LambdaUpdateWrapper<SysUser>()
                            .in(SysUser::getUserId, changedUserIds));
            // 跳过原本就符合的记录时，也要确认整批目标仍然存在。
            if (updated < userIds.size()) {
                requireUsers(userIds);
            }
        }

        // 2. 按整批修改后的结果检查管理员，通过后才安排注销。
        adminGuard.checkLastAdmin();
        saTokenGrantCache.revokeAfterCommit(changedUserIds);
    }

    /**
     * 删除账号及其专属关联，保留浏览与操作历史。
     *
     * @param userIds 账号 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteUsers(List<Long> userIds) {
        // 1. 先确认整批账号都存在，避免删到一半才发现有人已被删除。
        requireUsers(userIds);

        // 2. 有人名下还有内容就整批拒绝。回收站文章、待审核的评论和回复也算。
        if (userMapper.hasOwnedContent(userIds)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "账号仍有文章、文件、评论或留言");
        }

        // 3. 删除账号后核对实际数量和剩余管理员。缺项或无人能管理时，账号和关联一起回滚。
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        if (userMapper.deleteByIds(userIds) != userIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        adminGuard.checkLastAdmin();

        // 4. 清理账号自己的第三方绑定、点赞、订阅和友链申请次数。
        oAuthMapper.delete(new LambdaQueryWrapper<SysUserOAuth>()
                .in(SysUserOAuth::getUserId, userIds));
        articleLikeMapper.delete(new LambdaQueryWrapper<BlogArticleLike>()
                .in(BlogArticleLike::getUserId, userIds));
        subscriptionMapper.delete(new LambdaQueryWrapper<BlogRssSubscription>()
                .in(BlogRssSubscription::getUserId, userIds));
        friendLinkQuotaMapper.deleteByIds(userIds);

        // 5. 保留已申请的友链，只清空申请人。
        friendLinkMapper.update(new LambdaUpdateWrapper<BlogFriendLink>()
                .in(BlogFriendLink::getApplicantId, userIds)
                .set(BlogFriendLink::getApplicantId, null));

        // 6. 浏览记录和操作日志继续保留，只清空其中的用户 ID。
        pageViewMapper.update(new LambdaUpdateWrapper<BlogPageView>()
                .in(BlogPageView::getUserId, userIds)
                .set(BlogPageView::getUserId, null));
        operationLogMapper.update(new LambdaUpdateWrapper<SysOperationLog>()
                .in(SysOperationLog::getUserId, userIds)
                .set(SysOperationLog::getUserId, null));

        // 7. 等删除提交成功，再让这些账号的所有设备退出登录。
        saTokenGrantCache.revokeAfterCommit(userIds);
    }

    /**
     * 核对整批账号，缺少任一项就拒绝操作。
     *
     * @param userIds 账号 ID 列表
     * @return 查到的账号及原状态
     */
    private List<SysUser> requireUsers(List<Long> userIds) {
        if (userIds.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .select(SysUser::getUserId, SysUser::getStatus)
                .in(SysUser::getUserId, userIds));
        if (users.size() != userIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return users;
    }

    /**
     * 根据本次提交的字段检查账号修改权限。
     *
     * @param userPatchDTO 本次提交的资料和角色
     */
    private void checkUserPatch(UserPatchDTO userPatchDTO) {
        // 1. 传了 roleIds 就算分配角色，包括清空或重新提交原来的角色。
        boolean roleIdsSubmitted = userPatchDTO.getRoleIds() != null;
        if (!userPatchDTO.hasProfile() && !roleIdsSubmitted) {
            throw new IllegalArgumentException("请至少提交一项账号资料或角色");
        }

        // 2. 同时改资料和角色时，两项权限缺一不可。
        if (userPatchDTO.hasProfile() && roleIdsSubmitted) {
            saTokenAuthorization.dataScope("sys:user:update", "sys:user:assignRole");
        } else {
            saTokenAuthorization.dataScope(roleIdsSubmitted ? "sys:user:assignRole" : "sys:user:update");
        }

        // 3. 换绑码必须和新邮箱一起提交。
        if (userPatchDTO.getEmailCode() != null && !userPatchDTO.hasEmail()) {
            throw new IllegalArgumentException("请同时提交新邮箱");
        }
    }

    /**
     * 核对全部待分配角色。
     *
     * @param selectedRoleIds 新增或修改时提交的角色 ID
     * @return 按主键升序排列的启用角色 ID
     */
    private List<Long> checkRoles(List<Long> selectedRoleIds) {
        if (selectedRoleIds == null || selectedRoleIds.isEmpty()) {
            return List.of();
        }
        // 1. 按角色 ID 排序，后面可以直接与账号原有的角色比较。
        List<Long> roleIds = selectedRoleIds.stream().sorted().toList();
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                .select(SysRole::getRoleId, SysRole::getStatus)
                .in(SysRole::getRoleId, roleIds));

        // 2. 先核对角色是否齐全，再检查是否有停用项。
        if (roles.size() != roleIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "角色不存在");
        }
        if (roles.stream().anyMatch(role -> role.getStatus() != 1)) {
            throw new IllegalArgumentException("不能分配停用的角色");
        }
        return roleIds;
    }

    /**
     * 保存这次选中的角色，判断账号实际能用的角色是否有变化。
     *
     * @param userId 目标账号 ID
     * @param selectedRoleIds 完整的角色 ID 列表
     * @return 启用角色集合是否改变
     */
    private boolean replaceRoles(Long userId, List<Long> selectedRoleIds) {
        // 1. 两边都按角色 ID 排序，顺序不同但选项相同就不用改。
        List<Long> roleIds = checkRoles(selectedRoleIds);
        List<UserRowVO.Role> originalRoles = userMapper.listUserRoles(List.of(userId));
        if (roleIds.equals(originalRoles.stream().map(UserRowVO.Role::getRoleId).toList())) {
            return false;
        }

        // 2. 用新列表替换旧关联。列表为空时，只删除旧关联。
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>()
                .eq(SysUserRole::getUserId, userId));
        if (!roleIds.isEmpty()) {
            userRoleMapper.insertUserRoles(userId, roleIds);
        }

        // 3. 判断是否需要重新登录时，只比较启用的角色。去掉停用角色不会改变权限。
        List<Long> enabledRoleIds = originalRoles.stream()
                .filter(role -> role.getStatus() == 1)
                .map(UserRowVO.Role::getRoleId)
                .toList();
        return !roleIds.equals(enabledRoleIds);
    }

    /**
     * 用列表相同的格式返回刚保存的账号，只查一条，不统计总数。
     *
     * @param userId 本次保存的账号 ID
     * @return 保存后的账号
     */
    private UserRowVO getUserById(Long userId) {
        Page<UserMapper.Profile> page = userMapper.pageUsers(
                new Page<>(1, 1, false), userId, null, null, null);
        if (page.getRecords().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "账号不存在");
        }
        return buildUserRows(page.getRecords()).getFirst();
    }

    /**
     * 一次查出当前页账号的全部角色，按账号组装列表。
     *
     * @param profiles 当前页账号资料
     * @return 与查询顺序一致的账号列表
     */
    private List<UserRowVO> buildUserRows(List<UserMapper.Profile> profiles) {
        if (profiles.isEmpty()) {
            return List.of();
        }

        // 1. 一次查出整页账号的角色，按用户 ID 分组，避免每个账号单独查一次。
        List<Long> userIds = profiles.stream().map(UserMapper.Profile::getUserId).toList();
        Map<Long, List<UserRowVO.Role>> rolesByUserId = userMapper.listUserRoles(userIds).stream()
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
            row.setRoles(rolesByUserId.getOrDefault(user.getUserId(), List.of()));
            row.setRoleIds(row.getRoles().stream().map(UserRowVO.Role::getRoleId).toList());
            return row;
        }).toList();
    }
}
