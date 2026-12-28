package com.xuan.service.system.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xuan.dto.system.LogQueryDTO;
import com.xuan.entity.system.SysOperationLog;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.mapper.system.OperationLogMapper;
import com.xuan.mapper.system.UserMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.model.DataScope;
import com.xuan.service.system.IOperationLogService;
import com.xuan.validation.DecimalId;
import com.xuan.vo.system.LogDetailVO;
import com.xuan.vo.system.LogTypeVO;
import com.xuan.vo.system.LogVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 后台操作日志服务实现类。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements IOperationLogService {

    private static final Pattern SNAPSHOT_ID = Pattern.compile(DecimalId.REGEXP);
    private static final Set<String> DISPLAYABLE_ERRORS = Set.of("FORBIDDEN", "UNIQUE_CONFLICT", "VALIDATION_ERROR",
            "INTERNAL_SERVER_ERROR");
    private static final Set<String> USER_GRANT_PERMISSIONS =
            Set.of("sys:user:create", "sys:user:update", "sys:user:assignRole");
    private static final Set<String> ROLE_GRANT_PERMISSIONS = Set.of("sys:role:update", "sys:role:grant");

    private final OperationLogMapper operationLogMapper;
    private final UserMapper userMapper;
    private final TransactionTemplate transactionTemplate;
    private final SaTokenAuthorization saTokenAuthorization;
    private final JsonMapper jsonMapper;

    /**
     * 返回审计使用的类型码，没有日志时也能加载完整选项。
     *
     * @return 操作类型筛选项
     */
    @Override
    public List<LogTypeVO> listLogTypes() {
        checkAll("sys:log:query");
        return Arrays.stream(OperationType.values())
                .map(type -> new LogTypeVO(type.getCode(), type.getLabel()))
                .toList();
    }

    /**
     * 分页查询日志，同一毫秒内的操作按日志 ID 倒序排列。
     *
     * @param logQueryDTO 日志筛选和分页参数
     * @return 仅含选中数量和操作摘要的分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public IPage<LogVO> pageLogs(LogQueryDTO logQueryDTO) {
        // 1. 先检查权限范围。查询时间由 MVC 按全局格式绑定，与审计表使用同一时区。
        checkAll("sys:log:query");
        LocalDateTime begin = logQueryDTO.getBegin();
        LocalDateTime end = logQueryDTO.getEnd();
        if (begin != null && end != null && !begin.isBefore(end)) {
            throw new IllegalArgumentException("开始时间须早于结束时间");
        }

        // 2. 只查审计表。操作人已被删除或权限码已停用时，仍能查到原来的操作。
        Long userId = logQueryDTO.getUserId();
        Long targetId = logQueryDTO.getTargetId();
        String type = logQueryDTO.getOperationType();
        String target = logQueryDTO.getOperationTarget();
        Integer result = logQueryDTO.getResult() == null ? null : Integer.valueOf(logQueryDTO.getResult());
        Page<SysOperationLog> logs = operationLogMapper.selectPage(
                new Page<>(logQueryDTO.getPage(), logQueryDTO.getPageSize()),
                new LambdaQueryWrapper<SysOperationLog>()
                    .eq(userId != null, SysOperationLog::getUserId, userId)
                    .eq(targetId != null, SysOperationLog::getTargetId, targetId)
                    .eq(type != null, SysOperationLog::getOperationType, type)
                    .eq(target != null, SysOperationLog::getOperationTarget, target)
                    .eq(result != null, SysOperationLog::getResult, result)
                    .ge(begin != null, SysOperationLog::getOperationTime, begin)
                    .lt(end != null, SysOperationLog::getOperationTime, end)
                    .orderByDesc(SysOperationLog::getOperationTime, SysOperationLog::getLogId));

        // 3. 只从当前页的快照中取数量，列表不带操作参数。
        return logs.convert(record -> {
            LogVO row = new LogVO();
            fillLog(row, record);
            List<String> ids = snapshotIds(readLogSnapshot(record).path("ids"));
            if (ids != null) {
                row.setSelectedCount((long) ids.size());
            }
            return row;
        });
    }

    /**
     * 查看操作详情，只返回允许展示的快照字段。
     *
     * @param logId 操作日志 ID
     * @return 操作日志详情
     */
    @Override
    public LogDetailVO getLogById(Long logId) {
        // 1. 先核对全站日志查询权限，再读取目标快照。
        checkAll("sys:log:query");
        SysOperationLog record = operationLogMapper.selectById(logId);
        if (record == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }

        // 2. 按操作目标提取白名单字段，详情不直接返回原始快照。
        LogDetailVO detail = new LogDetailVO();
        fillLog(detail, record);
        detail.setOperationData(displayData(record.getOperationTarget(), readLogSnapshot(record)));
        return detail;
    }

    /**
     * 清理选中日志，清理结果由控制器上的审计切面另行记录。
     *
     * @param logIds 要清理的日志 ID 列表
     */
    @Override
    @Transactional
    public void batchDeleteLogs(List<Long> logIds) {
        // 1. 日志清理要求全部数据范围。
        checkAll("sys:log:delete");

        // 2. 先核齐整批目标，不能按筛选条件清空日志。
        if (logIds.isEmpty() || operationLogMapper.selectCount(new LambdaQueryWrapper<SysOperationLog>()
                .in(SysOperationLog::getLogId, logIds)) != logIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }

        // 3. 只按主键删除。实际删除数不符时回滚，不能只清掉一部分。
        if (operationLogMapper.deleteByIds(logIds) != logIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }
    }

    /**
     * 日志不开放仅查看或清理本人记录的权限。
     *
     * @param permission 本次查询或清理所需的权限码
     */
    private void checkAll(String permission) {
        if (saTokenAuthorization.dataScope(SecurityConst.ADMIN_ACCESS, permission) != DataScope.ALL) {
            throw new NotPermissionException(permission);
        }
    }

    /**
     * 读取历史参数，损坏的快照不影响同页其他记录，也不输出原文。
     *
     * @param record 操作日志
     * @return 参数对象，缺失或格式不符时返回空对象
     */
    private JsonNode readLogSnapshot(SysOperationLog record) {
        // 个人中心只记录操作目标和结果，即使旧快照中混入批量 ID 也不展示。
        if (record.getOperationTarget() != null && record.getOperationTarget().startsWith("me:")) {
            return jsonMapper.createObjectNode();
        }
        if (record.getOperationData() != null) {
            try {
                JsonNode data = jsonMapper.readTree(record.getOperationData());
                if (data.isObject()) {
                    return data;
                }
            } catch (JacksonException ex) {
                log.debug("操作日志参数无法解析，日志 ID={}", record.getLogId());
            }
        }
        return jsonMapper.createObjectNode();
    }

    /**
     * 填充列表和详情共用的字段，不把历史异常原文交给客户端。
     *
     * @param target 列表项或详情
     * @param record 操作日志
     */
    private void fillLog(LogVO target, SysOperationLog record) {
        target.setLogId(record.getLogId());
        target.setUserId(record.getUserId());
        target.setOperationType(record.getOperationType());
        target.setOperationTarget(record.getOperationTarget());
        target.setTargetId(record.getTargetId());
        target.setPermissionCode(record.getPermissionCode());
        target.setResult(record.getResult());
        target.setErrorMessage(displayErrorCode(record.getErrorMessage()));
        target.setIpAddress(record.getIpAddress());
        target.setOperationTime(record.getOperationTime());
    }

    /**
     * 只展示审计切面产生的错误码，避免泄露 SQL 和异常原文。
     *
     * @param message 原错误摘要
     * @return 可展示的错误码，无法识别时为空
     */
    private static String displayErrorCode(String message) {
        if (message == null || DISPLAYABLE_ERRORS.contains(message) || message.matches("HTTP_[45][0-9]{2}")) {
            return message;
        }
        return Arrays.stream(AuthException.Code.values()).anyMatch(code -> code.name().equals(message))
                ? message : null;
    }

    /**
     * 保留批量目标和自删操作人，表单只取对应模块允许的字段。
     *
     * @param target 操作目标
     * @param data 操作快照
     * @return 可展示的参数，没有匹配字段时为空对象
     */
    private static Map<String, Object> displayData(String target, JsonNode data) {
        // 1. 按实际目标计算数量，防止数量和展示的 ID 列表不一致。
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> ids = snapshotIds(data.path("ids"));
        if (ids != null) {
            result.put("ids", ids);
            result.put("count", Integer.toString(ids.size()));
        }
        String operatorId = snapshotId(data.path("operatorId"));
        if ("sys:user".equals(target) && operatorId != null) {
            result.put("operatorId", operatorId);
        }

        // 2. 批量状态表单只属于这些目标。审核和封禁各有自己的表单。
        switch (target) {
            case "sys:user", "sys:role", "sys:permission", "sys:menu", "blog:category", "blog:article",
                    "blog:link", "blog:music", "blog:rss", "home:social", "cv:experience", "cv:skill" ->
                    copyForm(data, result, target, "statusDTO", "status");
            case null, default -> { }
        }

        // 3. 授权码和其他表单也按目标筛选，不能直接复制原始对象。
        switch (target) {
            case "sys:user" -> {
                copyGrantPermissions(data, result, USER_GRANT_PERMISSIONS);
                copyForm(data, result, target, "createDTO", "status", "roleIds");
                copyForm(data, result, target, "patchDTO", "status", "roleIds");
            }
            case "sys:role" -> {
                copyGrantPermissions(data, result, ROLE_GRANT_PERMISSIONS);
                copyForm(data, result, target, "createDTO", "roleCode", "roleName", "dataScope", "status");
                copyForm(data, result, target, "patchDTO", "roleName", "dataScope", "status", "permissionIds", "menuIds");
            }
            case "sys:permission" -> {
                copyForm(data, result, target, "createDTO", "permissionCode", "permissionName", "module", "status");
                copyForm(data, result, target, "updateDTO", "permissionName", "module", "status");
            }
            case "sys:menu" -> {
                copyForm(data, result, target, "orderDTO", "parentId");
                for (String form : List.of("createDTO", "updateDTO")) {
                    copyForm(data, result, target, form, "menuCode", "parentId", "menuName", "menuType", "permissionId",
                            "sortOrder", "isVisible", "keepAlive", "status");
                }
            }
            case "blog:config" -> {
                String key = data.path("configKey").asString("");
                if (Set.of("site", "comment", "message").contains(key)) {
                    result.put("configKey", key);
                }
                copyForm(data, result, target, "form", "isPublic");
            }
            case "home:social", "cv:experience", "cv:skill", "blog:music" ->
                    copyForm(data, result, target, "form", "status", "sortOrder");
            case "blog:comment", "blog:message" -> copyForm(data, result, target, "reviewStatusDTO", "status");
            case "blog:visitor" -> copyForm(data, result, target, "visitorBlockDTO", "isBlocked");
            case "blog:article" -> copyForm(data, result, target, "form", "status", "visibility");
            case "blog:link" -> copyForm(data, result, target, "form", "status", "sortOrder", "applicantId");
            case "blog:category" -> {
                copyForm(data, result, target, "categoryAddDTO", "categoryName", "slug", "sortOrder", "status");
                copyForm(data, result, target, "categoryDTO", "categoryName", "slug", "sortOrder");
            }
            case "blog:tag" -> copyForm(data, result, target, "tagDTO", "tagName", "slug");
            case null, default -> { }
        }
        return result;
    }

    /**
     * 同时修改资料和授权时，只展示当前目标允许的权限码，保持快照顺序。
     *
     * @param data 操作快照
     * @param result 可展示的参数
     * @param allowedPermissions 账号或角色操作允许记录的权限码
     */
    private static void copyGrantPermissions(JsonNode data, Map<String, Object> result, Set<String> allowedPermissions) {
        JsonNode permissions = data.path("permissionCodes");
        if (!permissions.isArray()) {
            return;
        }
        List<String> permissionCodes = new ArrayList<>();
        for (JsonNode permission : permissions) {
            if (permission.isString() && allowedPermissions.contains(permission.stringValue())) {
                permissionCodes.add(permission.stringValue());
            }
        }
        if (!permissionCodes.isEmpty()) {
            result.put("permissionCodes", permissionCodes);
        }
    }

    /**
     * 按字段检查值的类型，避免允许的标量字段中夹带任意 JSON。
     *
     * @param data 操作快照
     * @param result 可展示的参数
     * @param target 操作目标，决定同名状态字段的取值范围
     * @param formKey 切面记录的表单审计键
     * @param fields 允许展示的字段名
     */
    private static void copyForm(JsonNode data, Map<String, Object> result, String target, String formKey,
                                 String... fields) {
        // 1. 只处理本次操作实际提交的表单对象。
        JsonNode form = data.path(formKey);
        if (!form.isObject()) {
            return;
        }

        // 2. 按允许展示的字段逐项核对类型，不能直接返回原始表单。
        Map<String, Object> values = new LinkedHashMap<>();
        for (String field : fields) {
            JsonNode value = form.path(field);
            switch (field) {
                case "roleIds", "permissionIds", "menuIds" -> {
                    List<String> ids = snapshotIds(value);
                    if (ids != null) {
                        values.put(field, ids);
                    }
                }
                case "parentId", "permissionId", "applicantId" -> {
                    // 菜单关联和友链申请人允许显式清空，非空 ID 统一返回字符串。
                    if (value.isNull()) {
                        values.put(field, null);
                    } else if (value.isIntegralNumber() && value.canConvertToLong() && value.longValue() > 0) {
                        values.put(field, Long.toString(value.longValue()));
                    }
                }
                case "status", "visibility", "isBlocked", "isPublic", "isVisible", "keepAlive", "sortOrder" -> {
                    if (value.isIntegralNumber() && value.canConvertToInt()
                            && isDisplayableNumber(target, formKey, field, value.intValue())) {
                        values.put(field, value.intValue());
                    }
                }
                default -> {
                    if (value.isString()) {
                        values.put(field, value.stringValue());
                    }
                }
            }
        }

        // 3. 没有可展示字段时省略整个表单。
        if (!values.isEmpty()) {
            result.put(formKey, values);
        }
    }

    /**
     * 按请求表单的约束核对数值。文章编辑可保存草稿，批量发布只能发布或下架。
     *
     * @param target 操作目标
     * @param formKey 快照中的表单键
     * @param field 数值字段名
     * @param value 已确认没有溢出的整数
     * @return 字段值符合业务取值范围时返回 true
     */
    private static boolean isDisplayableNumber(String target, String formKey, String field, int value) {
        return switch (field) {
            case "sortOrder" -> true;
            case "visibility" -> value == 1 || value == 2;
            case "isBlocked", "isPublic", "isVisible", "keepAlive" -> value == 0 || value == 1;
            case "status" -> switch (target) {
                case "blog:comment", "blog:message", "blog:rss" -> value == 1 || value == 2;
                case "blog:article" -> value == 1 || value == 2 || value == 0 && "form".equals(formKey);
                case "blog:link" -> value >= 0 && value <= 2;
                default -> value == 0 || value == 1;
            };
            default -> false;
        };
    }

    /**
     * 按审计切面写入的顺序读取字符串 ID，任一项无效就忽略整个数组。
     *
     * @param items 批量目标或表单中的 ID 数组
     * @return 有效的 ID 列表，空数组表示清空授权，字段缺失或无效时返回 null
     */
    private static List<String> snapshotIds(JsonNode items) {
        if (!items.isArray()) {
            return null;
        }
        List<String> ids = new ArrayList<>(items.size());
        for (JsonNode item : items) {
            String id = snapshotId(item);
            if (id == null) {
                return null;
            }
            ids.add(id);
        }
        return ids;
    }

    /**
     * 只接受审计切面写入的正整数十进制字符串。
     *
     * @param value 操作人或数组中的 ID
     * @return 有效 ID，类型不符或超出范围时返回 null
     */
    private static String snapshotId(JsonNode value) {
        if (!value.isString()) {
            return null;
        }
        String text = value.stringValue();
        if (!SNAPSHOT_ID.matcher(text).matches()
                || text.length() == 19 && text.compareTo(Long.toString(Long.MAX_VALUE)) > 0) {
            return null;
        }
        return text;
    }

    /**
     * 异步保存操作日志，日志写入失败时不影响业务结果。
     *
     * @param operationLog 请求线程采集的操作日志
     */
    @Override
    @Async
    public void saveLogAsync(SysOperationLog operationLog) {
        try {
            // 1. 日志在单独的事务里保存。写入前再查一次，操作人可能已经删掉了自己的账号。
            transactionTemplate.executeWithoutResult(status -> {
                if (operationLog.getUserId() != null) {
                    operationLog.setUserId(userMapper.findHistoryUserId(operationLog.getUserId()));
                }

                // 2. 账号已删除时把用户 ID 留空，操作内容和结果仍然保留。
                operationLogMapper.insert(operationLog);
            });
        } catch (RuntimeException ex) {
            log.warn("操作日志保存失败，目标={}，类型={}，异常={}", operationLog.getOperationTarget(),
                    operationLog.getOperationType(), ex.getClass().getSimpleName());
        }
    }
}
