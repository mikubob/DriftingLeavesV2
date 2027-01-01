package xyz.xuan.server.controller.admin;

import cn.dev33.satoken.SaManager;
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
import xyz.xuan.pojo.dto.admin.StatusDTO;
import xyz.xuan.pojo.dto.admin.UserCreateDTO;
import xyz.xuan.pojo.dto.admin.UserDTO;
import xyz.xuan.pojo.dto.admin.UserQueryDTO;
import xyz.xuan.pojo.dto.admin.UserRoleDTO;
import xyz.xuan.pojo.enums.OperationType;
import xyz.xuan.pojo.enums.UploadEnum;
import xyz.xuan.pojo.vo.ImageUploadVO;
import xyz.xuan.pojo.vo.admin.UserDetailVO;
import xyz.xuan.pojo.vo.admin.UserVO;
import xyz.xuan.server.annotation.AccessLimit;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.FileRecordService;
import xyz.xuan.server.service.UserRoleService;
import xyz.xuan.server.service.UserService;

/**
 * 用户管理接口
 */
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserRoleService userRoleService;
    private final FileRecordService fileRecordService;

    /**
     * 分页浏览或搜索用户
     *
     * @param userQueryDTO 分页和筛选条件
     * @return 用户分页结果
     */
    @GetMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:user:list")
    public ResponseResult<PageResult<UserVO>> getUserPage(@Valid UserQueryDTO userQueryDTO) {
        return ResponseResult.ok(userService.getUserPage(userQueryDTO));
    }

    /**
     * 查询用户资料及关联角色
     *
     * @param id 用户 ID
     * @return 用户详情
     */
    @GetMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:user:details")
    public ResponseResult<UserDetailVO> getUserDetail(@PathVariable @Positive Long id) {
        return ResponseResult.ok(userService.getUserDetail(id));
    }

    /**
     * 新增用户
     *
     * @param userCreateDTO 用户资料和初始密码
     * @return 新增用户的 ID
     */
    @PostMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.USER_ADD)
    @LogOperation(action = OperationType.ADD, targetType = "用户")
    public ResponseResult<Long> addUser(@Valid @RequestBody UserCreateDTO userCreateDTO) {
        Long userId = userService.addUser(userCreateDTO);
        return ResponseResult.ok(userId);
    }

    /**
     * 编辑用户资料
     *
     * @param id      用户 ID
     * @param userDTO 用户资料
     * @return 编辑结果
     */
    @PutMapping("/{id}")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = AuthConstants.USER_UPDATE)
    @LogOperation(action = OperationType.UPDATE, targetType = "用户")
    public ResponseResult<Void> updateUser(@PathVariable @Positive Long id, @Valid @RequestBody UserDTO userDTO) {
        userService.updateUser(id, userDTO);
        return ResponseResult.ok();
    }

    /**
     * 启用或停用用户
     *
     * @param id        用户 ID
     * @param statusDTO 启停参数
     * @return 启停结果
     */
    @PutMapping("/{id}/status")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:user:status:update")
    @LogOperation(action = OperationType.STATUS, targetType = "用户")
    public ResponseResult<Void> updateUserStatus(@PathVariable @Positive Long id,
                                                 @Valid @RequestBody StatusDTO statusDTO) {
        userService.updateUserStatus(id, statusDTO.getStatus());
        return ResponseResult.ok();
    }

    /**
     * 批量删除用户及其关联数据
     *
     * @param batchIdDTO 待删除的用户 ID 列表
     * @return 删除结果
     */
    @DeleteMapping
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, value = "system:user:delete")
    @LogOperation(action = OperationType.DELETE, targetType = "用户")
    public ResponseResult<Void> deleteUsers(@Valid @RequestBody BatchIdDTO batchIdDTO) {
        userService.deleteUsers(batchIdDTO.getIds());
        return ResponseResult.ok();
    }

    /**
     * 更新用户的角色
     *
     * @param id          用户 ID
     * @param userRoleDTO 最终保留的角色
     * @return 设置结果
     */
    @PutMapping("/{id}/roles")
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.USER_ROLE_ADD, AuthConstants.USER_ROLE_DELETE})
    @LogOperation(action = OperationType.SET_ROLES, targetType = "用户")
    public ResponseResult<Void> setUserRoles(@PathVariable @Positive Long id,
                                             @Valid @RequestBody UserRoleDTO userRoleDTO) {
        userRoleService.setUserRoles(id, userRoleDTO.getRoleIds());
        return ResponseResult.ok();
    }

    /**
     * 上传创建或编辑用户时选取的头像
     *
     * @param file 头像图片
     * @return 头像对象键和预览地址
     */
    @PostMapping("/images")
    @AccessLimit(seconds = 60, maxCount = 5)
    @SaCheckPermission(type = AuthConstants.ADMIN_LOGIN_TYPE, mode = SaMode.OR,
            value = {AuthConstants.USER_ADD, AuthConstants.USER_UPDATE})
    @LogOperation(action = OperationType.UPLOAD, targetType = "用户头像")
    public ResponseResult<ImageUploadVO> uploadUserAvatar(@RequestParam("file") MultipartFile file) {
        Long uploaderId = SaManager.getStpLogic(AuthConstants.ADMIN_LOGIN_TYPE).getLoginIdAsLong();
        return ResponseResult.ok(fileRecordService.uploadImage(file, UploadEnum.USER_AVATAR, uploaderId, null));
    }
}
