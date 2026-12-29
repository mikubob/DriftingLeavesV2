package com.xuan.service.site.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.constant.SecurityConst;
import com.xuan.dto.AdminLinkDTO;
import com.xuan.dto.LinkQueryDTO;
import com.xuan.entity.site.BlogFriendLink;
import com.xuan.entity.system.SysUser;
import com.xuan.mapper.site.FriendLinkMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.SaTokenAuthorization;
import com.xuan.service.media.IFileService;
import com.xuan.service.site.IFriendLinkService;
import com.xuan.utils.IdUtil;
import com.xuan.utils.LikeUtil;
import com.xuan.utils.UrlUtil;
import com.xuan.vo.OrderItemVO;
import com.xuan.vo.site.AdminLinkVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 友链服务实现类。
 */
@Service
@RequiredArgsConstructor
public class FriendLinkServiceImpl implements IFriendLinkService {

    private final FriendLinkMapper friendLinkMapper;
    private final SaTokenAuthorization saTokenAuthorization;
    private final IFileService fileService;
    private final UserMapper userMapper;

    @Override
    public Page<AdminLinkVO> pageFriendLinks(LinkQueryDTO linkQueryDTO) {
        // 1. 关键词按字面匹配，避免把百分号和下划线解释为通配符。
        String keyword = LikeUtil.escape(linkQueryDTO.getKeyword());
        Long linkId = linkQueryDTO.getId();
        Long applicantId = linkQueryDTO.getApplicantId();
        LambdaQueryWrapper<BlogFriendLink> query = new LambdaQueryWrapper<BlogFriendLink>()
                .eq(linkId != null, BlogFriendLink::getLinkId, linkId)
                .eq(linkQueryDTO.getStatus() != null, BlogFriendLink::getStatus, linkQueryDTO.getStatus())
                .eq(linkQueryDTO.getSource() != null, BlogFriendLink::getSource, linkQueryDTO.getSource())
                .eq(applicantId != null, BlogFriendLink::getApplicantId, applicantId)
                .like(keyword != null, BlogFriendLink::getLinkName, keyword)
                .orderByAsc(BlogFriendLink::getSortOrder, BlogFriendLink::getLinkId);

        // 2. 分页统计和记录共用筛选条件，完整排序另行读取。
        Page<BlogFriendLink> page = friendLinkMapper.selectPage(
                new Page<>(linkQueryDTO.getPage(), linkQueryDTO.getPageSize()), query);
        Page<AdminLinkVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(toLinks(page.getRecords()));
        return result;
    }

    @Override
    @Transactional
    public AdminLinkVO addFriendLink(AdminLinkDTO adminLinkDTO) {
        // 1. 检查操作权限，再按当前账号的文件范围核对图片。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:link:create");
        checkLink(adminLinkDTO, null);

        // 2. 后台创建的友链固定标记为 ADMIN，不占用博客申请次数。
        BlogFriendLink link = BeanUtil.copyProperties(adminLinkDTO, BlogFriendLink.class);
        link.setSource("ADMIN");
        friendLinkMapper.insert(link);
        return toLinks(List.of(link)).getFirst();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AdminLinkVO updateFriendLink(Long linkId, AdminLinkDTO adminLinkDTO) {
        // 1. 读取原申请人，只在换绑时核对新账号。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:link:update");
        BlogFriendLink current = friendLinkMapper.selectById(linkId);
        if (current == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
        checkLink(adminLinkDTO, current.getApplicantId());

        // 2. 来源始终保留，申请人只有在表单明确指定时才更新。
        BlogFriendLink changes = BeanUtil.copyProperties(adminLinkDTO, BlogFriendLink.class);
        friendLinkMapper.update(changes, new LambdaUpdateWrapper<BlogFriendLink>()
                .eq(BlogFriendLink::getLinkId, linkId)
                .set(changes.getAvatar() == null, BlogFriendLink::getAvatar, null)
                .set(changes.getDescription() == null, BlogFriendLink::getDescription, null)
                .set(adminLinkDTO.hasApplicantId() && changes.getApplicantId() == null, BlogFriendLink::getApplicantId, null));

        // 3. 原值保存也可能影响零行，直接用回读结果判断记录是否还在。
        BlogFriendLink friendLink = friendLinkMapper.selectById(linkId);
        if (friendLink == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
        return toLinks(List.of(friendLink)).getFirst();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void batchUpdateFriendLinkStatus(List<Long> linkIds, Integer status) {
        // 1. 核对操作权限，空列表不执行更新。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:link:update");
        IdUtil.requireIds(linkIds);

        // 2. 下架不解除账号绑定，也不改变来源。
        int updated = friendLinkMapper.update(new BlogFriendLink(), new LambdaUpdateWrapper<BlogFriendLink>()
                .in(BlogFriendLink::getLinkId, linkIds)
                .ne(BlogFriendLink::getStatus, status)
                .set(BlogFriendLink::getStatus, status));

        // 3. 状态相同的记录会被跳过。若少了目标，回滚这批已写入的状态。
        if (updated < linkIds.size() && friendLinkMapper.selectCount(new LambdaQueryWrapper<BlogFriendLink>()
                .in(BlogFriendLink::getLinkId, linkIds)) != linkIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
    }

    @Override
    public List<OrderItemVO> getFriendLinkOrder() {
        return friendLinkMapper.selectList(new LambdaQueryWrapper<BlogFriendLink>()
                        .select(BlogFriendLink::getLinkId, BlogFriendLink::getLinkName, BlogFriendLink::getSortOrder)
                        .orderByAsc(BlogFriendLink::getSortOrder, BlogFriendLink::getLinkId))
                .stream()
                .map(item -> new OrderItemVO(item.getLinkId(), item.getLinkName(), item.getSortOrder()))
                .toList();
    }

    @Override
    @Transactional
    public void updateFriendLinkOrder(List<Long> linkIds) {
        // 1. 包含所有状态，拒绝过期的列表或分页结果。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:link:update");
        List<Long> currentLinkIds = friendLinkMapper.selectObjs(new LambdaQueryWrapper<BlogFriendLink>()
                .select(BlogFriendLink::getLinkId));
        if (!IdUtil.isCompleteOrder(linkIds, currentLinkIds)) {
            throw new IllegalArgumentException("请提交全部友链的 ID，每项恰好一次");
        }

        // 2. 即使相对顺序未变，也要消除并列值和空档。
        friendLinkMapper.updateFriendLinkOrder(linkIds);
    }

    @Override
    @Transactional
    public void batchDeleteFriendLinks(List<Long> linkIds) {
        // 1. 先核对删除权限，空列表不执行删除。
        saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, "blog:link:delete");
        IdUtil.requireIds(linkIds);

        // 2. 用实际删除行数核齐整批，缺少任一项时回滚。
        if (friendLinkMapper.deleteByIds(linkIds) != linkIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "友链不存在");
        }
    }

    /**
     * 新绑定只接受启用账号，重复占用由申请人唯一索引统一拦截。
     *
     * @param adminLinkDTO 友链表单
     * @param currentId 原绑定账号，新增时为 null
     */
    private void checkLink(AdminLinkDTO adminLinkDTO, Long currentId) {
        // 1. 只在实际换绑时检查账号。停用账号的原绑定可以保留或解除。
        Long applicantId = adminLinkDTO.getApplicantId();
        if (applicantId != null && !applicantId.equals(currentId)) {
            if (!userMapper.exists(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getUserId, applicantId)
                    .eq(SysUser::getStatus, 1))) {
                throw new IllegalArgumentException("请选择启用的账号");
            }
        }

        // 2. 校验公开地址，不向友站发起请求。
        if (!UrlUtil.isWebUrl(URI.create(adminLinkDTO.getUrl()))) {
            throw new IllegalArgumentException("友站地址不合法");
        }
        fileService.checkPublicImage(adminLinkDTO.getAvatar());
    }

    /**
     * 按本页申请人批量查昵称，避免逐条查询账号或输出登录资料。
     *
     * @param links 当前页或刚保存的友链
     * @return 带申请人摘要的后台友链，未绑定时摘要为 null
     */
    private List<AdminLinkVO> toLinks(List<BlogFriendLink> links) {
        // 1. 没有绑定时跳过账号查询。
        List<Long> applicantIds = links.stream()
                .map(BlogFriendLink::getApplicantId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, AdminLinkVO.Applicant> applicants = applicantIds.isEmpty() ? Map.of()
                : userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                                .select(SysUser::getUserId, SysUser::getNickname)
                                .in(SysUser::getUserId, applicantIds))
                        .stream()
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
