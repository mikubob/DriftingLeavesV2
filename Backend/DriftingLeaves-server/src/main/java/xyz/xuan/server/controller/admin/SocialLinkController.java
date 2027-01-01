package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.BatchOrderDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkDTO;
import xyz.xuan.pojo.dto.admin.SocialLinkQueryDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.SocialLinkVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.SocialLinkService;

/**
 * 社交链接管理接口
 */
@RestController("adminSocialLinkController")
@RequestMapping("/admin/social-links")
@RequiredArgsConstructor
public class SocialLinkController {

    private final SocialLinkService socialLinkService;

    /**
     * 分页浏览或搜索社交链接
     *
     * @param socialLinkQueryDTO 分页和筛选条件
     * @return 社交链接分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:social-link:list")
    public ResponseResult<PageResult<SocialLinkVO>> getSocialLinkPage(@Valid SocialLinkQueryDTO socialLinkQueryDTO) {
        return ResponseResult.ok(socialLinkService.getSocialLinkPage(socialLinkQueryDTO));
    }

    /**
     * 查询社交链接详情
     *
     * @param id 社交链接 ID
     * @return 社交链接详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:social-link:details")
    public ResponseResult<SocialLinkVO> getSocialLinkDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(socialLinkService.getSocialLinkDetail(id));
    }

    /**
     * 新增社交链接
     *
     * @param socialLinkDTO 链接表单
     * @return 新增链接的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.SOCIAL_LINK_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "社交链接")
    public ResponseResult<Long> addSocialLink(@Valid @RequestBody SocialLinkDTO socialLinkDTO) {
        Long socialLinkId = socialLinkService.addSocialLink(socialLinkDTO);
        return ResponseResult.ok(socialLinkId);
    }

    /**
     * 编辑社交链接
     *
     * @param id            社交链接 ID
     * @param socialLinkDTO 链接表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.SOCIAL_LINK_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "社交链接")
    public ResponseResult<Void> updateSocialLink(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody SocialLinkDTO socialLinkDTO) {
        socialLinkService.updateSocialLink(id, socialLinkDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整社交链接的展示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:social-link:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "社交链接")
    public ResponseResult<Void> updateSocialLinkOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        socialLinkService.updateSocialLinkOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏社交链接
     *
     * @param visibleDTO 链接 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:social-link:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "社交链接")
    public ResponseResult<Void> updateSocialLinkVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        socialLinkService.updateSocialLinkVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除社交链接
     *
     * @param batchIdDTO 待删除的链接 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:social-link:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "社交链接")
    public ResponseResult<Void> deleteSocialLinks(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        socialLinkService.deleteSocialLinks(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 上传社交图标或二维码
     *
     * @param kind 图片用途
     * @param file 单张图片
     * @return 对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.SOCIAL_LINK_ADD, AuthConstants.SOCIAL_LINK_UPDATE})
    @LogOperation(action = OperationType.UPLOAD, targetType = "社交图片")
    public ResponseResult<ImageUploadVO> uploadSocialLinkImage(@RequestParam("kind") String kind,
                                                               @RequestParam("file") MultipartFile file) {
        return ResponseResult.ok(socialLinkService.uploadSocialLinkImage(kind, file));
    }
}
