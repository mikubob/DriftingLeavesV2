package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import xyz.xuan.common.constants.AuthConstants;
import xyz.xuan.common.result.PageResult;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.dto.admin.BatchIdDTO;
import xyz.xuan.pojo.dto.admin.FileRecordQueryDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.vo.admin.FilePreviewVO;
import xyz.xuan.pojo.vo.admin.FileRecordVO;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FileRecordService;

/**
 * 文件管理接口
 */
@RestController
@RequestMapping("/admin/files")
@RequiredArgsConstructor
public class FileRecordController {

    private final FileRecordService fileRecordService;

    /**
     * 分页查询上传文件
     *
     * @param fileRecordQueryDTO 分页和筛选条件
     * @return 文件分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:file:list")
    public ResponseResult<PageResult<FileRecordVO>> getFileRecordPage(@Valid FileRecordQueryDTO fileRecordQueryDTO) {
        return ResponseResult.ok(fileRecordService.getFileRecordPage(fileRecordQueryDTO));
    }

    /**
     * 获取文件预览地址
     *
     * @param id 文件 ID
     * @return 临时预览地址
     */
    @GetMapping("/{id}/preview")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:file:preview")
    public ResponseResult<FilePreviewVO> getFilePreview(@PathVariable @Positive Long id) {
        return ResponseResult.ok(fileRecordService.getFilePreview(id));
    }

    /**
     * 逐个永久删除文件
     *
     * @param batchIdDTO 待删除的文件 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:file:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "文件")
    public ResponseResult<Void> deleteFiles(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        fileRecordService.deleteFiles(batchIdDTO.getIds());
        return ResponseResult.ok();
    }
}
