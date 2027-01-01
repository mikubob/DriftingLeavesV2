package xyz.xuan.server.service.impl;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.pojo.dto.admin.LogRetentionDTO;
import xyz.xuan.pojo.dto.admin.OwnerProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteFeatureDTO;
import xyz.xuan.pojo.dto.admin.SiteProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteReviewDTO;
import xyz.xuan.pojo.entity.OwnerProfile;
import xyz.xuan.pojo.entity.SiteSetting;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.OwnerProfileVO;
import xyz.xuan.pojo.vo.admin.SiteSettingVO;
import xyz.xuan.pojo.vo.home.PublicOwnerProfileVO;
import xyz.xuan.pojo.vo.home.SiteVO;
import xyz.xuan.server.mapper.SiteSettingMapper;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.OwnerProfileService;
import xyz.xuan.server.service.SiteSettingService;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * 维护单站点的公开资料和互动设置
 */
@Service("siteSettingService")
@RequiredArgsConstructor
public class SiteSettingServiceImpl extends ServiceImpl<SiteSettingMapper, SiteSetting> implements SiteSettingService {

    // 初始化脚本中网站和站长共用的站点 ID
    private static final Long SITE_ID = 1L;

    private final OwnerProfileService ownerProfileService;
    private final FileRecordService fileRecordService;

    /**
     * 组合网站和站长资料，批量生成已登记图片的预览地址
     *
     * @return 含原对象键的后台表单
     */
    @Override
    public SiteSettingVO getSiteSetting() {
        SiteSetting siteSetting = getCurrentSiteSetting();
        OwnerProfile ownerProfile = getOwnerProfile();
        SiteSettingVO detail = BeanUtil.copyProperties(siteSetting, SiteSettingVO.class);
        OwnerProfileVO owner = BeanUtil.copyProperties(ownerProfile, OwnerProfileVO.class);
        detail.setOwner(owner);

        List<String> imageKeys = Stream.of(detail.getLogo(), detail.getFavicon(),
                        owner.getAvatar(), owner.getCardBackground())
                .filter(Objects::nonNull)
                .toList();
        if (imageKeys.isEmpty()) {
            return detail;
        }
        Map<String, String> imageUrls = fileRecordService.getImageUrls(imageKeys);
        detail.setLogoUrl(imageUrls.get(detail.getLogo()));
        detail.setFaviconUrl(imageUrls.get(detail.getFavicon()));
        owner.setAvatarUrl(imageUrls.get(owner.getAvatar()));
        owner.setCardBackgroundUrl(imageUrls.get(owner.getCardBackground()));
        return detail;
    }

    /**
     * 公开图片字段只使用访问地址，文件删除后返回空值
     *
     * @return 首页和博客的公开资料
     */
    @Override
    public SiteVO getPublicSite() {
        SiteSettingVO detail = getSiteSetting();
        SiteVO site = BeanUtil.copyProperties(detail, SiteVO.class, "logo", "favicon", "owner");
        site.setLogo(detail.getLogoUrl());
        site.setFavicon(detail.getFaviconUrl());

        OwnerProfileVO owner = detail.getOwner();
        PublicOwnerProfileVO publicOwner = BeanUtil.copyProperties(owner, PublicOwnerProfileVO.class,
                "avatar", "cardBackground");
        publicOwner.setAvatar(owner.getAvatarUrl());
        publicOwner.setCardBackground(owner.getCardBackgroundUrl());
        site.setOwner(publicOwner);
        return site;
    }

    /**
     * 保存网站资料，允许清空可选字段
     *
     * @param siteProfileDTO 网站资料表单
     */
    @Override
    public void updateSiteProfile(SiteProfileDTO siteProfileDTO) {
        SiteSetting siteSetting = getCurrentSiteSetting();
        Map<UploadEnum, String> newImages = new EnumMap<>(UploadEnum.class);
        String logo = siteProfileDTO.getLogo();
        String favicon = siteProfileDTO.getFavicon();
        if (logo != null && !logo.equals(siteSetting.getLogo())) {
            newImages.put(UploadEnum.SITE_LOGO, logo);
        }
        if (favicon != null && !favicon.equals(siteSetting.getFavicon())) {
            newImages.put(UploadEnum.SITE_FAVICON, favicon);
        }
        boolean imagesValid = fileRecordService.hasImages(newImages);
        if (!imagesValid) {
            throw new BusinessException(400, "图片引用无效");
        }

        boolean updated = lambdaUpdate()
                .eq(SiteSetting::getId, SITE_ID)
                .set(SiteSetting::getSiteName, siteProfileDTO.getSiteName().strip())
                .set(SiteSetting::getDescription, siteProfileDTO.getDescription())
                .set(SiteSetting::getLogo, logo)
                .set(SiteSetting::getFavicon, favicon)
                .set(SiteSetting::getRecordInfo, siteProfileDTO.getRecordInfo())
                .set(SiteSetting::getStartTime, siteProfileDTO.getStartTime())
                .set(SiteSetting::getHeaderNotification, siteProfileDTO.getHeaderNotification())
                .set(SiteSetting::getSidebarAnnouncement, siteProfileDTO.getSidebarAnnouncement())
                .set(SiteSetting::getFooterCopyright, siteProfileDTO.getFooterCopyright())
                .update();
        if (!updated) {
            throw new BusinessException(500, "网站资料保存失败");
        }
    }

    /**
     * 独立保存站长资料卡
     *
     * @param ownerProfileDTO 站长资料表单
     */
    @Override
    public void updateOwnerProfile(OwnerProfileDTO ownerProfileDTO) {
        OwnerProfile owner = getOwnerProfile();
        Map<UploadEnum, String> newImages = new EnumMap<>(UploadEnum.class);
        String avatar = ownerProfileDTO.getAvatar();
        String background = ownerProfileDTO.getCardBackground();
        if (avatar != null && !avatar.equals(owner.getAvatar())) {
            newImages.put(UploadEnum.OWNER_AVATAR, avatar);
        }
        if (background != null && !background.equals(owner.getCardBackground())) {
            newImages.put(UploadEnum.OWNER_BACKGROUND, background);
        }
        boolean imagesValid = fileRecordService.hasImages(newImages);
        if (!imagesValid) {
            throw new BusinessException(400, "图片引用无效");
        }

        boolean updated = ownerProfileService.lambdaUpdate()
                .eq(OwnerProfile::getSiteId, SITE_ID)
                .set(OwnerProfile::getNickname, ownerProfileDTO.getNickname())
                .set(OwnerProfile::getAvatar, avatar)
                .set(OwnerProfile::getIntro, ownerProfileDTO.getIntro())
                .set(OwnerProfile::getCardBackground, background)
                .update();
        if (!updated) {
            throw new BusinessException(500, "站长资料保存失败");
        }
    }

    /**
     * 仅更新评论、留言和友链申请的开放状态
     *
     * @param siteFeatureDTO 开放开关表单
     */
    @Override
    public void updateSiteFeature(SiteFeatureDTO siteFeatureDTO) {
        boolean updated = lambdaUpdate()
                .eq(SiteSetting::getId, SITE_ID)
                .set(SiteSetting::getCommentEnabled, siteFeatureDTO.getCommentEnabled())
                .set(SiteSetting::getGuestbookEnabled, siteFeatureDTO.getGuestbookEnabled())
                .set(SiteSetting::getLinkApplyEnabled, siteFeatureDTO.getLinkApplyEnabled())
                .update();
        if (!updated) {
            throw new BusinessException(500, "开放开关保存失败");
        }
    }

    /**
     * 仅更新评论和留言的审核开关
     *
     * @param siteReviewDTO 审核开关表单
     */
    @Override
    public void updateSiteReview(SiteReviewDTO siteReviewDTO) {
        boolean updated = lambdaUpdate()
                .eq(SiteSetting::getId, SITE_ID)
                .set(SiteSetting::getCommentReview, siteReviewDTO.getCommentReview())
                .set(SiteSetting::getGuestbookReview, siteReviewDTO.getGuestbookReview())
                .update();
        if (!updated) {
            throw new BusinessException(500, "审核开关保存失败");
        }
    }

    /**
     * 仅更新登录日志和操作日志各自的保留天数
     *
     * @param logRetentionDTO 两类日志的保留设置
     * @throws BusinessException 站点设置未保存
     */
    @Override
    public void updateLogRetention(LogRetentionDTO logRetentionDTO) {
        boolean updated = lambdaUpdate()
                .eq(SiteSetting::getId, SITE_ID)
                .set(SiteSetting::getLoginLogRetentionDays, logRetentionDTO.getLoginLogRetentionDays())
                .set(SiteSetting::getOperationLogRetentionDays, logRetentionDTO.getOperationLogRetentionDays())
                .update();
        if (!updated) {
            throw new BusinessException(500, "日志保留天数保存失败");
        }
    }

    /**
     * 读取登录日志保留天数
     *
     * @return 保留天数，站点未初始化时为空
     */
    @Override
    public Integer getLoginLogRetentionDays() {
        return lambdaQuery()
                .select(SiteSetting::getLoginLogRetentionDays)
                .eq(SiteSetting::getId, SITE_ID)
                .oneOpt()
                .map(SiteSetting::getLoginLogRetentionDays)
                .orElse(null);
    }

    /**
     * 读取操作日志保留天数
     *
     * @return 保留天数，站点未初始化时为空
     */
    @Override
    public Integer getOperationLogRetentionDays() {
        return lambdaQuery()
                .select(SiteSetting::getOperationLogRetentionDays)
                .eq(SiteSetting::getId, SITE_ID)
                .oneOpt()
                .map(SiteSetting::getOperationLogRetentionDays)
                .orElse(null);
    }

    /**
     * 按站点图片用途检查对应表单的编辑权限
     *
     * @param kind 图片用途
     * @param file 上传图片
     * @return 对象键和预览地址
     * @throws BusinessException 用途或图片无效、上传失败
     */
    @Override
    public ImageUploadVO uploadSiteImage(String kind, MultipartFile file) {
        UploadEnum uploadEnum = switch (kind) {
            case "LOGO" -> UploadEnum.SITE_LOGO;
            case "FAVICON" -> UploadEnum.SITE_FAVICON;
            case "AVATAR" -> UploadEnum.OWNER_AVATAR;
            case "BACKGROUND" -> UploadEnum.OWNER_BACKGROUND;
            default -> throw new BusinessException(400, "图片用途无效");
        };
        StpLogic admin = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE);
        if (uploadEnum == UploadEnum.SITE_LOGO || uploadEnum == UploadEnum.SITE_FAVICON) {
            admin.checkPermission(AuthConstants.SITE_PROFILE_UPDATE);
        } else {
            admin.checkPermission(AuthConstants.OWNER_PROFILE_UPDATE);
        }
        Long uploaderId = admin.getLoginIdAsLong();
        return fileRecordService.uploadImage(file, uploadEnum, uploaderId, SITE_ID);
    }

    /**
     * 查询初始化脚本创建的站点
     *
     * @return 站点设置
     */
    @Override
    public SiteSetting getCurrentSiteSetting() {
        SiteSetting siteSetting = getById(SITE_ID);
        if (siteSetting == null) {
            throw new BusinessException(500, "站点设置未初始化");
        }
        return siteSetting;
    }

    /**
     * 查询站点对应的公开资料卡
     *
     * @return 站长资料
     */
    private OwnerProfile getOwnerProfile() {
        OwnerProfile owner = ownerProfileService.getById(SITE_ID);
        if (owner == null) {
            throw new BusinessException(500, "站长资料未初始化");
        }
        return owner;
    }

    /**
     * 只更新站点设置，保留已回收文章的到期时间
     *
     * @param articleTrashDays 保留天数，0 不自动清理
     */
    @Override
    public void updateArticleTrashDays(Integer articleTrashDays) {
        boolean updated = lambdaUpdate()
                .eq(SiteSetting::getId, SITE_ID)
                .set(SiteSetting::getArticleTrashDays, articleTrashDays)
                .update();
        if (!updated) {
            throw new BusinessException(500, "回收站保留天数保存失败");
        }
    }
}
