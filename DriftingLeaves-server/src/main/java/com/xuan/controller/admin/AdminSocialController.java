package com.xuan.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.xuan.annotation.OperationLog;
import com.xuan.dto.BatchIdsDTO;
import com.xuan.dto.BinaryStatusDTO;
import com.xuan.dto.CatalogQueryDTO;
import com.xuan.dto.IdListDTO;
import com.xuan.dto.site.SocialDTO;
import com.xuan.enumeration.OperationType;
import com.xuan.result.Result;
import com.xuan.service.site.ISocialService;
import com.xuan.vo.site.SocialVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端社交链接接口。
 */
@Slf4j
@RestController
@RequestMapping("/admin/socials")
@RequiredArgsConstructor
public class AdminSocialController {

    private final ISocialService socialService;

    /**
     * 查询后台社交链接。
     *
     * @param socialLinkQueryDTO 社交链接筛选条件
     * @return 未筛选时包含隐藏项的完整列表
     */
    @GetMapping
    @SaCheckPermission("home:social:query")
    public Result<List<SocialVO>> listSocialLinks(@Valid @ModelAttribute CatalogQueryDTO socialLinkQueryDTO) {
        log.debug("查询后台社交链接");
        return Result.ok(socialService.listSocialLinks(socialLinkQueryDTO));
    }

    /**
     * 新增社交链接。
     *
     * @param socialDTO 社交链接表单
     * @return 含新 ID 的社交链接
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckPermission("home:social:create")
    @OperationLog(value = OperationType.CREATE, target = "home:social", targetId = "#result.data.socialId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<SocialVO> addSocialLink(@Valid @RequestBody SocialDTO socialDTO) {
        SocialVO result = socialService.addSocialLink(socialDTO);
        log.info("新增社交链接成功，社交链接 ID={}", result.getSocialId());
        return Result.ok(result);
    }

    /**
     * 编辑社交链接。
     *
     * @param socialId 社交链接 ID
     * @param socialDTO 社交链接表单
     * @return 编辑后的社交链接
     */
    @PutMapping("/{socialId}")
    @SaCheckPermission("home:social:update")
    @OperationLog(value = OperationType.UPDATE, target = "home:social", targetId = "#socialId",
            fieldsKey = "form", fields = {"status", "sortOrder"})
    public Result<SocialVO> updateSocialLink(
            @PathVariable Long socialId,
            @Valid @RequestBody SocialDTO socialDTO) {
        SocialVO result = socialService.updateSocialLink(socialId, socialDTO);
        log.info("编辑社交链接成功，社交链接 ID={}", socialId);
        return Result.ok(result);
    }

    /**
     * 批量修改社交链接状态。
     *
     * @param socialLinkStatusDTO 所选记录和目标状态
     * @return 操作结果
     */
    @PutMapping("/status")
    @SaCheckPermission("home:social:update")
    @OperationLog(value = OperationType.STATUS, target = "home:social", targetId = "#socialLinkStatusDTO.ids",
            fieldsKey = "statusDTO", fields = {"status"})
    public Result<Void> batchUpdateSocialLinkStatus(@Valid @RequestBody BinaryStatusDTO socialLinkStatusDTO) {
        socialService.batchUpdateSocialLinkStatus(socialLinkStatusDTO.getIds(), socialLinkStatusDTO.getStatus());
        log.info("批量修改社交链接状态成功，数量={}，状态={}", socialLinkStatusDTO.getIds().size(), socialLinkStatusDTO.getStatus());
        return Result.ok(null);
    }

    /**
     * 保存社交链接完整顺序。
     *
     * @param socialLinkOrderDTO 全部记录的目标顺序
     * @return 操作结果
     */
    @PutMapping("/order")
    @SaCheckPermission("home:social:update")
    @OperationLog(value = OperationType.SORT_ORDER, target = "home:social", targetId = "#socialLinkOrderDTO.ids")
    public Result<Void> updateSocialLinkOrder(@Valid @RequestBody IdListDTO socialLinkOrderDTO) {
        socialService.updateSocialLinkOrder(socialLinkOrderDTO.getIds());
        log.info("保存社交链接排序成功，数量={}", socialLinkOrderDTO.getIds().size());
        return Result.ok(null);
    }

    /**
     * 批量删除社交链接。
     *
     * @param socialIds 所选社交链接 ID 列表
     * @return 操作结果
     */
    @DeleteMapping
    @SaCheckPermission("home:social:delete")
    @OperationLog(value = OperationType.DELETE, target = "home:social", targetId = "#socialIds")
    public Result<Void> batchDeleteSocialLinks(
            @RequestParam("ids") @Size(min = 1, max = BatchIdsDTO.MAX_IDS) List<Long> socialIds) {
        socialService.batchDeleteSocialLinks(socialIds);
        log.info("批量删除社交链接成功，数量={}", socialIds.size());
        return Result.ok(null);
    }
}
