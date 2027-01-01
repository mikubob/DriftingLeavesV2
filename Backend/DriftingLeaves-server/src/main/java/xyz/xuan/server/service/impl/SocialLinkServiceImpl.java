package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.constants.MessageConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.pojo.dto.admin.OrderItemDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkQueryDTO;
import xyz.xuan.pojo.entity.SocialLink;
import xyz.xuan.pojo.enums.IconTypeEnum;
import xyz.xuan.pojo.enums.SocialActionTypeEnum;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.enums.VisibleEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SocialLinkVO;
import xyz.xuan.pojo.vo.home.PublicSocialLinkVO;
import xyz.xuan.server.mapper.SocialLinkMapper;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.SocialLinkService;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 维护站长社交链接及三端共用的展示顺序
 */
@Service("socialLinkService")
@RequiredArgsConstructor
public class SocialLinkServiceImpl extends ServiceImpl<SocialLinkMapper, SocialLink> implements SocialLinkService {

    private final SocialLinkMapper socialLinkMapper;
    private final FileRecordService fileRecordService;

    /**
     * 按名称、动作和显示状态筛选，同序按 ID 升序
     *
     * @param socialLinkQueryDTO 分页和筛选条件
     * @return 社交链接分页结果
     */
    @Override
    public PageResult<SocialLinkVO> getSocialLinkPage(SocialLinkQueryDTO socialLinkQueryDTO) {
        String keyword = socialLinkQueryDTO.getLikeKeyword();
        Integer actionType = socialLinkQueryDTO.getActionType();
        Integer isVisible = socialLinkQueryDTO.getIsVisible();
        Page<SocialLink> page = new Page<>(socialLinkQueryDTO.getPageNum(), socialLinkQueryDTO.getPageSize());
        lambdaQuery()
                .like(StrUtil.isNotEmpty(keyword), SocialLink::getName, keyword)
                .eq(actionType != null, SocialLink::getActionType, actionType)
                .eq(isVisible != null, SocialLink::getIsVisible, isVisible)
                .orderByAsc(SocialLink::getOrderNum, SocialLink::getId)
                .page(page);
        return new PageResult<>(page.getTotal(), buildSocialLinkViews(page.getRecords()));
    }

    /**
     * 读取链接表单并补充图片预览
     *
     * @param socialLinkId 社交链接 ID
     * @return 链接详情
     */
    @Override
    public SocialLinkVO getSocialLinkDetail(Long socialLinkId) {
        SocialLink socialLink = getSocialLink(socialLinkId);
        return buildSocialLinkViews(List.of(socialLink)).getFirst();
    }

    /**
     * 查询单条社交链接，包含隐藏项
     *
     * @param socialLinkId 社交链接 ID
     * @return 社交链接
     * @throws BusinessException 链接不存在
     */
    private SocialLink getSocialLink(Long socialLinkId) {
        SocialLink socialLink = getById(socialLinkId);
        if (socialLink == null) {
            throw new BusinessException(404, MessageConstants.SOCIAL_LINK_NOT_FOUND);
        }
        return socialLink;
    }

    /**
     * 仅对自定义图标和二维码批量签名
     *
     * @param socialLinks 社交链接列表
     * @return 已登记图片的对象键和签名地址
     */
    private Map<String, String> getImageUrls(List<SocialLink> socialLinks) {
        List<String> imageKeys = new ArrayList<>();
        for (SocialLink link : socialLinks) {
            if (link.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
                imageKeys.add(link.getIcon());
            }
            if (link.getActionType() == SocialActionTypeEnum.SHOW_QR_CODE.getCode()) {
                imageKeys.add(link.getActionValue());
            }
        }
        return fileRecordService.getImageUrls(imageKeys);
    }

    /**
     * 后台保留原对象键，预览地址单独返回
     *
     * @param socialLinks 社交链接列表
     * @return 带预览地址的链接列表
     */
    private List<SocialLinkVO> buildSocialLinkViews(List<SocialLink> socialLinks) {
        Map<String, String> imageUrls = getImageUrls(socialLinks);
        List<SocialLinkVO> links = BeanUtil.copyToList(socialLinks, SocialLinkVO.class);
        for (SocialLinkVO link : links) {
            if (link.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
                link.setIconUrl(imageUrls.get(link.getIcon()));
            }
            if (link.getActionType() == SocialActionTypeEnum.SHOW_QR_CODE.getCode()) {
                link.setActionUrl(imageUrls.get(link.getActionValue()));
            }
        }
        return links;
    }

    /**
     * 只展示可见链接，图片字段使用签名地址，文件已删除时返回空值
     *
     * @return 三端共用的公开社交链接
     */
    @Override
    public List<PublicSocialLinkVO> getPublicSocialLinks() {
        List<SocialLink> socialLinks = lambdaQuery()
                .eq(SocialLink::getIsVisible, VisibleEnum.VISIBLE.getCode())
                .orderByAsc(SocialLink::getOrderNum, SocialLink::getId)
                .list();
        Map<String, String> imageUrls = getImageUrls(socialLinks);
        List<PublicSocialLinkVO> publicLinks = BeanUtil.copyToList(socialLinks, PublicSocialLinkVO.class);
        for (PublicSocialLinkVO link : publicLinks) {
            if (link.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
                link.setIcon(imageUrls.get(link.getIcon()));
            }
            if (link.getActionType() == SocialActionTypeEnum.SHOW_QR_CODE.getCode()) {
                link.setActionValue(imageUrls.get(link.getActionValue()));
            }
        }
        return publicLinks;
    }

    /**
     * 新增链接，默认显示且排序为零
     *
     * @param socialLinkDTO 链接表单
     * @return 新增链接的 ID
     */
    @Override
    public Long addSocialLink(SocialLinkDTO socialLinkDTO) {
        SocialLink socialLink = buildSocialLink(socialLinkDTO, null);
        socialLink.setOrderNum(0);
        socialLink.setIsVisible(VisibleEnum.VISIBLE.getCode());
        boolean saved = save(socialLink);
        if (!saved) {
            throw new BusinessException(500, "社交链接保存失败");
        }
        return socialLink.getId();
    }

    /**
     * 编辑链接资料，保留当前排序和显示状态
     *
     * @param socialLinkId  社交链接 ID
     * @param socialLinkDTO 链接表单
     * @throws BusinessException 链接不存在或图片引用无效
     */
    @Override
    public void updateSocialLink(Long socialLinkId, SocialLinkDTO socialLinkDTO) {
        SocialLink current = getSocialLink(socialLinkId);
        SocialLink socialLink = buildSocialLink(socialLinkDTO, current);
        socialLink.setId(socialLinkId);
        boolean updated = updateById(socialLink);
        if (!updated) {
            throw new BusinessException(404, MessageConstants.SOCIAL_LINK_NOT_FOUND);
        }
    }

    /**
     * 按用途核对新选图片，类型和对象键均未改变时允许保留已删除文件的原键
     *
     * @param socialLinkDTO 链接表单
     * @param current       当前记录，新增时为空
     * @return 可写入的链接资料
     * @throws BusinessException 新图片未登记或用途不符
     */
    private SocialLink buildSocialLink(SocialLinkDTO socialLinkDTO, SocialLink current) {
        SocialLink socialLink = BeanUtil.copyProperties(socialLinkDTO, SocialLink.class);
        socialLink.setName(socialLink.getName().strip());
        socialLink.setIcon(socialLink.getIcon().strip());
        socialLink.setActionValue(socialLink.getActionValue().strip());

        Map<UploadEnum, String> newImages = new EnumMap<>(UploadEnum.class);
        if (socialLink.getIconType() == IconTypeEnum.CUSTOM.getCode()) {
            if (current == null || !socialLink.getIconType().equals(current.getIconType())
                    || !socialLink.getIcon().equals(current.getIcon())) {
                newImages.put(UploadEnum.SOCIAL_ICON, socialLink.getIcon());
            }
        }
        if (socialLink.getActionType() == SocialActionTypeEnum.SHOW_QR_CODE.getCode()) {
            if (current == null || !socialLink.getActionType().equals(current.getActionType())
                    || !socialLink.getActionValue().equals(current.getActionValue())) {
                newImages.put(UploadEnum.SOCIAL_QR, socialLink.getActionValue());
            }
        }
        boolean imagesValid = fileRecordService.hasImages(newImages);
        if (!imagesValid) {
            throw new BusinessException(400, "图片引用无效");
        }
        return socialLink;
    }

    /**
     * 只更新提交的排序项，任一链接不存在时整批回滚
     *
     * @param items 链接排序项
     * @throws BusinessException 链接不存在
     */
    @Override
    @Transactional
    public void updateSocialLinkOrder(List<OrderItemDTO> items) {
        for (OrderItemDTO item : items) {
            SocialLink socialLink = BeanUtil.copyProperties(item, SocialLink.class);
            boolean updated = updateById(socialLink);
            if (!updated) {
                throw new BusinessException(404, MessageConstants.SOCIAL_LINK_NOT_FOUND);
            }
        }
    }

    /**
     * 按去重后的 ID 批量显隐，更新数量不足时回滚
     *
     * @param socialLinkIds 社交链接 ID 列表
     * @param isVisible     0 隐藏，1 显示
     * @throws BusinessException 链接不存在
     */
    @Override
    @Transactional
    public void updateSocialLinkVisibility(List<Long> socialLinkIds, Integer isVisible) {
        Set<Long> uniqueIds = new LinkedHashSet<>(socialLinkIds);
        SocialLink socialLink = SocialLink.builder().isVisible(isVisible).build();
        int updated = socialLinkMapper.update(socialLink, Wrappers.<SocialLink>lambdaUpdate()
                .in(SocialLink::getId, uniqueIds));
        if (updated != uniqueIds.size()) {
            throw new BusinessException(404, MessageConstants.SOCIAL_LINK_NOT_FOUND);
        }
    }

    /**
     * 删除指定链接，跳过缺失记录并保留已上传文件
     *
     * @param socialLinkIds 社交链接 ID 列表
     */
    @Override
    public void deleteSocialLinks(List<Long> socialLinkIds) {
        removeByIds(new LinkedHashSet<>(socialLinkIds));
    }

    /**
     * 按用途登记社交图片，上传时尚未指定链接 ID
     *
     * @param kind 图片用途
     * @param file 单张图片
     * @return 对象键和预览地址
     * @throws BusinessException 用途或图片无效、上传失败
     */
    @Override
    public ImageUploadVO uploadSocialLinkImage(String kind, MultipartFile file) {
        UploadEnum uploadEnum = switch (kind) {
            case "ICON" -> UploadEnum.SOCIAL_ICON;
            case "QR" -> UploadEnum.SOCIAL_QR;
            default -> throw new BusinessException(400, "图片用途无效");
        };
        Long uploaderId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return fileRecordService.uploadImage(file, uploadEnum, uploaderId, null);
    }
}
