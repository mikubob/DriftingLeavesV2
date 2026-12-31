package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FileRecordService;

/**
 * 用户管理接口
 */
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class UserController {

    private final FileRecordService fileRecordService;

    /**
     * 上传创建或编辑用户时选取的头像
     *
     * @param file 头像图片
     * @return 头像对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = "admin", value = {"system:user:add", "system:user:update"}, mode = SaMode.OR)
    @LogOperation(action = "上传", targetType = "用户头像")
    public ResponseResult<ImageUploadVO> uploadUserAvatar(@RequestParam("file") MultipartFile file) {
        Long uploaderId = SaManager.getStpLogic("admin").getLoginIdAsLong();
        return ResponseResult.ok(fileRecordService.uploadUserAvatar(file, uploaderId, null));
    }
}
