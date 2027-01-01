package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.LogRetentionDTO;
import xyz.xuan.pojo.dto.admin.OwnerProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteFeatureDTO;
import xyz.xuan.pojo.dto.admin.SiteProfileDTO;
import xyz.xuan.pojo.dto.admin.SiteReviewDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SiteSettingVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.SiteSettingService;

/**
 * 站点设置与站长资料接口
 */
@RestController("adminSiteController")
@RequestMapping("/admin/site")
@RequiredArgsConstructor
public class SiteController {

    private final SiteSettingService siteSettingService;

    /**
     * 查询各组表单和保留天数
     *
     * @return 后台站点设置
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:website:details")
    public ResponseResult<SiteSettingVO> getSiteSetting() {
        return ResponseResult.ok(siteSettingService.getSiteSetting());
    }

    /**
     * 编辑网站资料
     *
     * @param siteProfileDTO 网站资料表单
     * @return 保存结果
     */
    @PutMapping("/profile")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.SITE_PROFILE_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "网站资料")
    public ResponseResult<Void> updateSiteProfile(@Valid @RequestBody SiteProfileDTO siteProfileDTO) {
        siteSettingService.updateSiteProfile(siteProfileDTO);
        return ResponseResult.ok();
    }

    /**
     * 编辑站长资料
     *
     * @param ownerProfileDTO 站长资料表单
     * @return 保存结果
     */
    @PutMapping("/owner")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.OWNER_PROFILE_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "站长资料")
    public ResponseResult<Void> updateOwnerProfile(@Valid @RequestBody OwnerProfileDTO ownerProfileDTO) {
        siteSettingService.updateOwnerProfile(ownerProfileDTO);
        return ResponseResult.ok();
    }

    /**
     * 设置开放开关
     *
     * @param siteFeatureDTO 开放开关表单
     * @return 保存结果
     */
    @PutMapping("/features")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:website:feature:update")
    @LogOperation(action = OperationType.SET, targetType = "开放开关")
    public ResponseResult<Void> updateSiteFeature(@Valid @RequestBody SiteFeatureDTO siteFeatureDTO) {
        siteSettingService.updateSiteFeature(siteFeatureDTO);
        return ResponseResult.ok();
    }

    /**
     * 设置审核开关
     *
     * @param siteReviewDTO 审核开关表单
     * @return 保存结果
     */
    @PutMapping("/reviews")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:website:review:update")
    @LogOperation(action = OperationType.SET, targetType = "审核开关")
    public ResponseResult<Void> updateSiteReview(@Valid @RequestBody SiteReviewDTO siteReviewDTO) {
        siteSettingService.updateSiteReview(siteReviewDTO);
        return ResponseResult.ok();
    }

    /**
     * 设置登录和操作日志的保留天数
     *
     * @param logRetentionDTO 日志保留设置
     * @return 设置结果
     */
    @PutMapping("/log-retention")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:website:log-retention:update")
    @LogOperation(action = OperationType.SET, targetType = "日志保留天数")
    public ResponseResult<Void> updateLogRetention(@Valid @RequestBody LogRetentionDTO logRetentionDTO) {
        siteSettingService.updateLogRetention(logRetentionDTO.getLogRetentionDays());
        return ResponseResult.ok();
    }

    /**
     * 按图片用途校验网站或站长资料的编辑权限并上传
     *
     * @param kind 图片用途
     * @param file 网站或站长图片
     * @return 对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @LogOperation(action = OperationType.UPLOAD, targetType = "站点图片")
    public ResponseResult<ImageUploadVO> uploadSiteImage(@RequestParam("kind") String kind,
                                                         @RequestParam("file") MultipartFile file) {
        return ResponseResult.ok(siteSettingService.uploadSiteImage(kind, file));
    }
}
