package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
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
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.BatchOrderDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagDTO;
import xyz.xuan.pojo.dto.admin.CategoryTagQueryDTO;
import xyz.xuan.pojo.dto.admin.VisibleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.CategoryTagVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.TagService;

/**
 * 标签管理接口
 */
@RestController("adminTagController")
@RequestMapping("/admin/tags")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    /**
     * 分页浏览或搜索标签
     *
     * @param tagQueryDTO 分页和筛选条件
     * @return 标签分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:list")
    public ResponseResult<PageResult<CategoryTagVO>> getTagPage(@Valid CategoryTagQueryDTO tagQueryDTO) {
        return ResponseResult.ok(tagService.getTagPage(tagQueryDTO));
    }

    /**
     * 查询标签详情
     *
     * @param id 标签 ID
     * @return 标签详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:details")
    public ResponseResult<CategoryTagVO> getTagDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(tagService.getTagDetail(id));
    }

    /**
     * 新增标签
     *
     * @param tagDTO 标签表单
     * @return 新增标签的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:add")
    @LogOperation(action = OperationType.ADD, targetType = "标签")
    public ResponseResult<Long> addTag(@Valid @RequestBody CategoryTagDTO tagDTO) {
        Long tagId = tagService.addTag(tagDTO);
        return ResponseResult.ok(tagId);
    }

    /**
     * 编辑标签名称和别名
     *
     * @param id     标签 ID
     * @param tagDTO 标签表单
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:update")
    @LogOperation(action = OperationType.UPDATE, targetType = "标签")
    public ResponseResult<Void> updateTag(@PathVariable @Positive Long id,
                                          @Valid @RequestBody CategoryTagDTO tagDTO) {
        tagService.updateTag(id, tagDTO);
        return ResponseResult.ok();
    }

    /**
     * 调整标签的显示顺序
     *
     * @param batchOrderDTO 排序项
     * @return 排序结果
     */
    @PutMapping("/order")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:sort")
    @LogOperation(action = OperationType.ORDER, targetType = "标签")
    public ResponseResult<Void> updateTagOrder(@Valid @RequestBody BatchOrderDTO batchOrderDTO) {
        tagService.updateTagOrder(batchOrderDTO.getItems());
        return ResponseResult.ok();
    }

    /**
     * 批量显示或隐藏标签
     *
     * @param visibleDTO 标签 ID 列表和显示状态
     * @return 设置结果
     */
    @PutMapping("/visibility")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:visible")
    @LogOperation(action = OperationType.VISIBILITY, targetType = "标签")
    public ResponseResult<Void> updateTagVisibility(@Valid @RequestBody VisibleDTO visibleDTO) {
        tagService.updateTagVisibility(visibleDTO.getIds(), visibleDTO.getIsVisible());
        return ResponseResult.ok();
    }

    /**
     * 批量删除标签
     *
     * @param batchIdDTO 待删除的标签 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "blog:tag:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "标签")
    public ResponseResult<Void> deleteTags(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        tagService.deleteTags(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
