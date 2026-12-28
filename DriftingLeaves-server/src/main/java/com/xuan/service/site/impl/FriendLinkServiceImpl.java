package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.site.AdminLinkDTO;
import com.xuan.dto.site.LinkQueryDTO;
import com.xuan.entity.site.BlogFriendLink;
import com.xuan.entity.system.SysUser;
import com.xuan.mapper.site.FriendLinkMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IFriendLinkService;
import com.xuan.utils.LikeUtils;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.AdminLinkVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 友链服务实现类。
 */
@Service
@RequiredArgsConstructor
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, BlogFriendLink>
        implements IFriendLinkService {

    private final SiteAccess siteAccess;
    private final IFileService fileService;
    private final UserMapper userMapper;

    /**
     * 按展示顺序查找后台友链。
     *
     * @param queryDTO 友链筛选条件和分页参数
     * @return 当前页的记录和总数
     */
    @Override
    public Page<AdminLinkVO> list(LinkQueryDTO queryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        String keyword = LikeUtils.escape(queryDTO.getKeyword());
        LambdaQueryWrapper<BlogFriendLink> query = new LambdaQueryWrapper<BlogFriendLink>()
                .eq(queryDTO.getId() != null, BlogFriendLink::getLinkId, queryDTO.getId())
                .eq(queryDTO.getStatus() != null, BlogFriendLink::getStatus, queryDTO.getStatus())
                .eq(queryDTO.getSource() != null, BlogFriendLink::getSource, queryDTO.getSource())
                .eq(queryDTO.getApplicantId() != null, BlogFriendLink::getApplicantId, queryDTO.getApplicantId())
                .like(keyword != null, BlogFriendLink::getLinkName, keyword)
                .orderByAsc(BlogFriendLink::getSortOrder, BlogFriendLink::getLinkId);

        // 2. 分页统计和记录共用筛选条件，完整排序另行读取。
        Page<BlogFriendLink> page = page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()), query);
        Page<AdminLinkVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toLinks(page.getRecords()));
        return result;
    }

    /**
     * 校验后新增友链。
     *
     * @param form 友链表单
     * @return 含 ID 和维护时间的友链
     */
    @Override
    @Transactional
    public AdminLinkVO create(AdminLinkDTO form) {
        // 1. 锁后重查权限，再按当前账号的文件范围核对图片。
        siteAccess.lockForWrite("blog:link:create", false);
        checkLink(form, null);

        // 2. 后台创建的友链固定标记为 ADMIN，不占用博客申请次数。
        BlogFriendLink link = BeanUtil.copyProperties(form, BlogFriendLink.class);
        link.setSource("ADMIN");
        save(link);
        return toLinks(List.of(link)).getFirst();
    }

    /**
     * 按完整表单更新友链，允许清空可选字段。
     *
     * @param linkId 友链 ID
     * @param form 友链表单
     * @return 保存后的友链
     */
    @Override
    @Transactional
    public AdminLinkVO update(Long linkId, AdminLinkDTO form) {
        // 1. 先锁待绑定账号，再锁友链，与删除账号的顺序一致。
        siteAccess.lockForWrite("blog:link:update", false);
        BlogFriendLink current = getById(linkId);
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
        checkLink(form, current.getApplicantId());
        checkIds(List.of(linkId));

        // 2. 来源始终保留，申请人只有在表单明确指定时才更新。
        baseMapper.update(new BlogFriendLink(), new LambdaUpdateWrapper<BlogFriendLink>()
                .eq(BlogFriendLink::getLinkId, linkId)
                .set(BlogFriendLink::getLinkName, form.getLinkName())
                .set(BlogFriendLink::getUrl, form.getUrl())
                .set(BlogFriendLink::getAvatar, form.getAvatar())
                .set(BlogFriendLink::getDescription, form.getDescription())
                .set(BlogFriendLink::getSortOrder, form.getSortOrder())
                .set(BlogFriendLink::getStatus, form.getStatus())
                .set(form.hasApplicantId(), BlogFriendLink::getApplicantId, form.getApplicantId()));
        return toLinks(List.of(getById(linkId))).getFirst();
    }

    /**
     * 核齐整批目标后只更新状态有变化的记录。
     *
     * @param ids 友链 ID 列表
     * @param status 审核状态，允许重新待审
     */
    @Override
    @Transactional
    public void changeStatus(List<Long> ids, Integer status) {
        // 1. 任意一项不存在时整批拒绝。
        siteAccess.lockForWrite("blog:link:update", false);
        checkIds(ids);

        // 2. 下架不解除账号绑定，也不改变来源。
        baseMapper.update(new BlogFriendLink(), new LambdaUpdateWrapper<BlogFriendLink>()
                .in(BlogFriendLink::getLinkId, ids)
                .ne(BlogFriendLink::getStatus, status)
                .set(BlogFriendLink::getStatus, status));
    }

    /**
     * 独立查询全部友链的顺序，避免返回账号资料。
     *
     * @return 按排序值和 ID 升序排列的全部记录
     */
    @Override
    public List<OrderItemVO> order() {
        return lambdaQuery().select(BlogFriendLink::getLinkId, BlogFriendLink::getLinkName, BlogFriendLink::getSortOrder)
                .orderByAsc(BlogFriendLink::getSortOrder, BlogFriendLink::getLinkId)
                .list().stream()
                .map(item -> new OrderItemVO(item.getLinkId(), item.getLinkName(), item.getSortOrder()))
                .toList();
    }

    /**
     * 核对完整集合，再按提交顺序从 0 重排。
     *
     * @param ids 全部友链的目标顺序
     */
    @Override
    @Transactional
    public void reorder(List<Long> ids) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        siteAccess.lockForWrite("blog:link:update", false);
        List<Long> current = baseMapper.selectObjs(new LambdaQueryWrapper<BlogFriendLink>()
                .select(BlogFriendLink::getLinkId)
                .orderByAsc(BlogFriendLink::getLinkId)
                .last("FOR UPDATE"));
        if (ids.isEmpty() || current.size() != ids.size() || !new HashSet<>(ids).containsAll(current)) {
            throw new IllegalArgumentException("请提交全部友链的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        baseMapper.updateOrder(ids);
    }

    /**
     * 整批删除友链，不返还博客申请次数。
     *
     * @param ids 所选友链 ID 列表
     */
    @Override
    @Transactional
    public void delete(List<Long> ids) {
        siteAccess.lockForWrite("blog:link:delete", false);
        checkIds(ids);
        removeByIds(ids);
    }

    /**
     * 按主键顺序锁定所选记录，缺少任一项时中止写入。
     *
     * @param ids 本次操作的友链 ID 列表
     */
    private void checkIds(List<Long> ids) {
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("请选择要操作的记录");
        }
        List<Long> lockedIds = baseMapper.selectObjs(new LambdaQueryWrapper<BlogFriendLink>()
                .select(BlogFriendLink::getLinkId)
                .in(BlogFriendLink::getLinkId, ids)
                .orderByAsc(BlogFriendLink::getLinkId)
                .last("FOR UPDATE"));
        if (lockedIds.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
    }

    /**
     * 新绑定只接受启用账号，重复占用由申请人唯一索引统一拦截。
     *
     * @param form 友链表单
     * @param currentId 原绑定账号，新增时为 null
     */
    private void checkLink(AdminLinkDTO form, Long currentId) {
        // 1. 只在实际换绑时检查账号。停用账号的原绑定可以保留或解除。
        Long applicantId = form.getApplicantId();
        if (applicantId != null && !applicantId.equals(currentId)) {
            List<SysUser> accounts = userMapper.lockUsers(List.of(applicantId));
            if (accounts.isEmpty() || accounts.getFirst().getStatus() != 1) {
                throw new IllegalArgumentException("请选择启用的账号");
            }
        }

        // 2. 校验公开地址，不向友站发起请求。
        if (!UrlUtil.isWebUrl(URI.create(form.getUrl()))) {
            throw new IllegalArgumentException("友站地址不合法");
        }
        fileService.checkPublicImage(form.getAvatar());
    }

    /**
     * 按本页申请人批量查昵称，避免逐条查询账号或输出登录资料。
     *
     * @param links 当前页或刚保存的友链
     * @return 带申请人摘要的后台友链，未绑定时摘要为 null
     */
    private List<AdminLinkVO> toLinks(List<BlogFriendLink> links) {
        // 1. 没有绑定时跳过账号查询。
        List<Long> ids = links.stream().map(BlogFriendLink::getApplicantId).filter(Objects::nonNull).toList();
        Map<Long, AdminLinkVO.Applicant> applicants = ids.isEmpty() ? Map.of()
                : userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .select(SysUser::getUserId, SysUser::getNickname)
                        .in(SysUser::getUserId, ids)).stream()
                .collect(Collectors.toMap(SysUser::getUserId,
                        user -> BeanUtil.copyProperties(user, AdminLinkVO.Applicant.class)));

        // 2. 保持友链原顺序，找不到账号时不展示申请人。
        return links.stream().map(link -> {
            AdminLinkVO item = BeanUtil.copyProperties(link, AdminLinkVO.class);
            if (link.getApplicantId() != null) {
                item.setApplicant(applicants.get(link.getApplicantId()));
            }
            return item;
        }).toList();
    }
}
