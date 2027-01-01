package xyz.xuan.server.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.FriendLinkSiteDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkDTO;
import xyz.xuan.pojo.dto.admin.FriendLinkQueryDTO;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.blog.FriendLinkApplyDTO;
import xyz.xuan.pojo.entity.FriendLink;
import xyz.xuan.pojo.entity.FriendLinkGroup;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.entity.User;
import xyz.xuan.pojo.enums.ReviewStatusEnum;
import xyz.xuan.pojo.enums.StatusEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.admin.FriendLinkDetailVO;
import xyz.xuan.pojo.vo.admin.FriendLinkListVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkGroupVO;
import xyz.xuan.pojo.vo.blog.PublicFriendLinkVO;
import xyz.xuan.server.mapper.FriendLinkMapper;
import xyz.xuan.server.mapper.UserMapper;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.FriendLinkGroupService;
import xyz.xuan.server.service.FriendLinkService;
import xyz.xuan.server.service.SiteSettingService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 处理博客友链申请、后台审核和分组展示
 */
@Service("friendLinkService")
@RequiredArgsConstructor
public class FriendLinkServiceImpl extends ServiceImpl<FriendLinkMapper, FriendLink> implements FriendLinkService {

    private final FriendLinkMapper friendLinkMapper;
    private final UserMapper userMapper;
    private final SiteSettingService siteSettingService;
    private final FriendLinkGroupService friendLinkGroupService;
    private final FileRecordService fileRecordService;

    /**
     * 按分组展示友链，公开页面只返回 Logo 访问地址
     *
     * @return 有公开友链的分组，未分组排最后
     */
    @Override
    public List<PublicFriendLinkGroupVO> getPublicFriendLinks() {
        List<PublicFriendLinkGroupVO> groups = friendLinkMapper.selectPublicFriendLinks();
        List<PublicFriendLinkVO> links = groups.stream()
                .flatMap(group -> group.getLinks().stream())
                .toList();
        Map<String, String> logoUrls = getLogoUrls(links.stream().map(PublicFriendLinkVO::getLogo).toList());
        for (PublicFriendLinkVO link : links) {
            link.setLogo(logoUrls.get(link.getLogo()));
        }
        return groups;
    }

    /**
     * 仅允许启用且邮箱已验证的博客账号在申请开放时提交
     *
     * @param friendLinkApplyDTO 网站资料
     * @return 待审友链 ID
     * @throws BusinessException 申请关闭、账号失效或邮箱未验证
     */
    @Override
    public Long applyFriendLink(FriendLinkApplyDTO friendLinkApplyDTO) {
        Long userId = StpUtil.getLoginIdAsLong();
        SiteSetting site = siteSettingService.getCurrentSiteSetting();
        if (site.getLinkApplyEnabled() != 1) {
            throw new BusinessException(403, "申请已关闭");
        }
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .select(User::getEmail, User::getEmailVerifiedTime, User::getId)
                .eq(User::getId, userId)
                .eq(User::getStatus, StatusEnum.ENABLED.getCode()));
        if (user == null) {
            throw new BusinessException(401, MessageConstants.LOGIN_EXPIRED);
        }
        if (StrUtil.isBlank(user.getEmail()) || user.getEmailVerifiedTime() == null) {
            throw new BusinessException(409, "请先验证邮箱");
        }

        FriendLink friendLink = buildFriendLink(friendLinkApplyDTO);
        friendLink.setUserId(userId);
        friendLink.setStatus(ReviewStatusEnum.PENDING.getCode());
        return saveFriendLink(friendLink);
    }

    /**
     * 按名称或网址原文搜索，叠加审核状态、分组和显隐条件
     *
     * @param friendLinkQueryDTO 分页和筛选条件
     * @return 不含申请人资料的分页结果
     */
    @Override
    public PageResult<FriendLinkListVO> getFriendLinkPage(FriendLinkQueryDTO friendLinkQueryDTO) {
        String keyword = friendLinkQueryDTO.getLikeKeyword();
        Integer status = friendLinkQueryDTO.getStatus();
        Long groupId = friendLinkQueryDTO.getGroupId();
        Integer isVisible = friendLinkQueryDTO.getIsVisible();
        Page<FriendLink> page = new Page<>(friendLinkQueryDTO.getPageNum(), friendLinkQueryDTO.getPageSize());
        lambdaQuery()
                .and(!keyword.isEmpty(), query -> query.like(FriendLink::getName, keyword)
                        .or().like(FriendLink::getUrl, keyword))
                .eq(status != null, FriendLink::getStatus, status)
                .eq(groupId != null, FriendLink::getGroupId, groupId)
                .eq(isVisible != null, FriendLink::getIsVisible, isVisible)
                .orderByAsc(FriendLink::getOrderNum, FriendLink::getId)
                .page(page);
        List<FriendLinkListVO> links = BeanUtil.copyToList(page.getRecords(), FriendLinkListVO.class);
        Map<String, String> logoUrls = getLogoUrls(links.stream().map(FriendLinkListVO::getLogo).toList());
        for (FriendLinkListVO link : links) {
            link.setLogoUrl(logoUrls.get(link.getLogo()));
        }
        return new PageResult<>(page.getTotal(), links);
    }

    /**
     * 查询申请人当前已验证的联系邮箱和 Logo 预览地址
     *
     * @param friendLinkId 友链 ID
     * @return 后台友链详情
     * @throws BusinessException 友链不存在
     */
    @Override
    public FriendLinkDetailVO getFriendLinkDetail(Long friendLinkId) {
        FriendLinkDetailVO detail = friendLinkMapper.selectFriendLinkDetail(friendLinkId);
        if (detail == null) {
            throw new BusinessException(404, MessageConstants.FRIEND_LINK_NOT_FOUND);
        }
        String logo = detail.getLogo();
        if (logo != null) {
            detail.setLogoUrl(getLogoUrls(List.of(logo)).get(logo));
        }
        return detail;
    }

    /**
     * 外链直接展示，已登记的对象键批量签名
     *
     * @param logos 原始 Logo 列表
     * @return 原值到访问地址的映射
     */
    private Map<String, String> getLogoUrls(List<String> logos) {
        Map<String, String> logoUrls = new HashMap<>();
        List<String> imageKeys = new ArrayList<>();
        for (String logo : logos) {
            if (logo == null) {
                continue;
            }
            if (logo.startsWith(UploadEnum.LINK_LOGO.getDirectory() + "/")) {
                imageKeys.add(logo);
            } else {
                logoUrls.put(logo, logo);
            }
        }
        if (!imageKeys.isEmpty()) {
            logoUrls.putAll(fileRecordService.getImageUrls(imageKeys));
        }
        return logoUrls;
    }

    /**
     * 后台直接添加的友链免审且没有申请人
     *
     * @param friendLinkDTO 网站资料和分组
     * @return 新增友链 ID
     */
    @Override
    public Long addFriendLink(FriendLinkDTO friendLinkDTO) {
        FriendLink friendLink = buildFriendLink(friendLinkDTO);
        checkGroup(friendLink.getGroupId());
        checkLogo(friendLink.getLogo(), null);
        friendLink.setStatus(ReviewStatusEnum.APPROVED.getCode());
        return saveFriendLink(friendLink);
    }

    /**
     * 规范化申请和后台表单中的网站资料
     *
     * @param friendLinkSiteDTO 网站表单
     * @return 待保存的友链
     */
    private FriendLink buildFriendLink(FriendLinkSiteDTO friendLinkSiteDTO) {
        FriendLink friendLink = BeanUtil.copyProperties(friendLinkSiteDTO, FriendLink.class);
        friendLink.setName(friendLink.getName().strip());
        friendLink.setUrl(friendLink.getUrl().strip());
        friendLink.setDescription(StrUtil.trimToNull(friendLink.getDescription()));
        friendLink.setLogo(StrUtil.trimToNull(friendLink.getLogo()));
        return friendLink;
    }

    /**
     * 保存申请或后台新增的友链，使用默认显隐和排序
     *
     * @param friendLink 待新增的友链
     * @return 新增友链 ID
     * @throws BusinessException 保存失败
     */
    private Long saveFriendLink(FriendLink friendLink) {
        boolean saved = save(friendLink);
        if (!saved) {
            throw new BusinessException(500, "友链保存失败");
        }
        return friendLink.getId();
    }

    /**
     * 仅更新表单字段，允许清空简介、Logo 和分组
     *
     * @param friendLinkId  友链 ID
     * @param friendLinkDTO 网站资料和分组
     * @throws BusinessException 友链、分组不存在或图片引用无效
     */
    @Override
    public void updateFriendLink(Long friendLinkId, FriendLinkDTO friendLinkDTO) {
        FriendLink current = getById(friendLinkId);
        if (current == null) {
            throw new BusinessException(404, MessageConstants.FRIEND_LINK_NOT_FOUND);
        }
        FriendLink friendLink = buildFriendLink(friendLinkDTO);
        checkGroup(friendLink.getGroupId());
        checkLogo(friendLink.getLogo(), current.getLogo());

        boolean updated = lambdaUpdate()
                .eq(FriendLink::getId, friendLinkId)
                .set(FriendLink::getName, friendLink.getName())
                .set(FriendLink::getUrl, friendLink.getUrl())
                .set(FriendLink::getDescription, friendLink.getDescription())
                .set(FriendLink::getLogo, friendLink.getLogo())
                .set(FriendLink::getGroupId, friendLink.getGroupId())
                .update();
        if (!updated) {
            throw new BusinessException(404, MessageConstants.FRIEND_LINK_NOT_FOUND);
        }
    }

    /**
     * 新选的对象键必须已按友链 Logo 登记，原键未变时允许保留
     *
     * @param logo        表单中的 Logo
     * @param currentLogo 当前 Logo，新增时为空
     */
    private void checkLogo(String logo, String currentLogo) {
        if (logo == null || logo.equals(currentLogo) || !logo.startsWith(UploadEnum.LINK_LOGO.getDirectory() + "/")) {
            return;
        }
        boolean logoValid = fileRecordService.hasImages(Map.of(UploadEnum.LINK_LOGO, logo));
        if (!logoValid) {
            throw new BusinessException(400, "图片引用无效");
        }
    }

    /**
     * 校验新增、编辑或审核时指定的分组
     *
     * @param groupId 分组 ID，空表示未分组
     * @throws BusinessException 指定的分组不存在
     */
    private void checkGroup(Long groupId) {
        if (groupId == null) {
            return;
        }
        FriendLinkGroup group = friendLinkGroupService.getById(groupId);
        if (group == null) {
            throw new BusinessException(404, MessageConstants.FRIEND_LINK_GROUP_NOT_FOUND);
        }
    }

    /**
     * 仅通过待审申请，任一目标缺失或已处理时整批回滚
     *
     * @param friendLinkIds 申请 ID 列表
     * @param groupId       分组 ID，空表示未分组
     * @throws BusinessException 分组不存在或申请不可审核
     */
    @Override
    @Transactional
    public void approveFriendLinks(List<Long> friendLinkIds, Long groupId) {
        checkGroup(groupId);
        Set<Long> uniqueIds = new LinkedHashSet<>(friendLinkIds);
        int updated = friendLinkMapper.update(Wrappers.<FriendLink>lambdaUpdate()
                .in(FriendLink::getId, uniqueIds)
                .eq(FriendLink::getStatus, ReviewStatusEnum.PENDING.getCode())
                .set(FriendLink::getStatus, ReviewStatusEnum.APPROVED.getCode())
                .set(FriendLink::getGroupId, groupId));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(409, "存在已处理或不可审核的友链申请");
        }
    }

    /**
     * 只更新提交的排序项，任一友链不存在时整批回滚
     *
     * @param items 友链排序项
     * @throws BusinessException 友链不存在
     */
    @Override
    @Transactional
    public void updateFriendLinkOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            FriendLink friendLink = BeanUtil.copyProperties(item, FriendLink.class);
            boolean updated = updateById(friendLink);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.FRIEND_LINK_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时回滚
     *
     * @param friendLinkIds 友链 ID 列表
     * @param isVisible     0 隐藏，1 显示
     * @throws BusinessException 友链不存在
     */
    @Override
    @Transactional
    public void updateFriendLinkVisibility(List<Long> friendLinkIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(friendLinkIds);
        FriendLink friendLink = FriendLink.builder().isVisible(isVisible).build();
        int updated = friendLinkMapper.update(friendLink, Wrappers.<FriendLink>lambdaUpdate()
                .in(FriendLink::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.FRIEND_LINK_NOT_FOUND);
        }
    }

    /**
     * 删除指定友链，跳过缺失记录并保留已上传文件
     *
     * @param friendLinkIds 友链 ID 列表
     */
    @Override
    public void deleteFriendLinks(List<Long> friendLinkIds) {
        removeByIds(new LinkedHashSet<>(friendLinkIds));
    }
}
