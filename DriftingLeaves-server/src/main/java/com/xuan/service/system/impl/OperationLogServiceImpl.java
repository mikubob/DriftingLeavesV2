package com.xuan.service.system.impl;

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.xuan.dto.system.LogQueryDTO;
import com.xuan.entity.SysOperationLog;
import com.xuan.enumeration.OperationType;
import com.xuan.exception.AuthException;
import com.xuan.mapper.OperationLogMapper;
import com.xuan.mapper.UserMapper;
import com.xuan.security.SecurityConst;
import com.xuan.security.authorization.AdminGuard;
import com.xuan.security.authorization.SaTokenAuthorization;
import com.xuan.security.cache.SaTokenGrantCache;
import com.xuan.security.model.DataScope;
import com.xuan.service.system.IOperationLogService;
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
public class OperationLogServiceImpl extends ServiceImpl<OperationLogMapper, SysOperationLog>
        implements IOperationLogService {

    private static final Pattern SNAPSHOT_ID = Pattern.compile("[1-9][0-9]{0,18}");
    private static final Set<String> DISPLAYABLE_ERRORS = Set.of("FORBIDDEN", "UNIQUE_CONFLICT", "VALIDATION_ERROR",
            "INTERNAL_SERVER_ERROR");
    private static final Set<String> GRANT_PERMISSIONS = Set.of("sys:role:update", "sys:role:grant",
            "sys:user:create", "sys:user:update", "sys:user:assignRole");

    private final UserMapper userMapper;
    private final TransactionTemplate transaction;
    private final AdminGuard adminGuard;
    private final SaTokenAuthorization authorization;
    private final SaTokenGrantCache grantCache;
    private final JsonMapper jsonMapper;

    /**
     * 返回审计使用的类型码，没有日志时也能加载完整选项。
     *
     * @return 操作类型筛选项
     */
    @Override
    public List<LogTypeVO> types() {
        checkAll("sys:log:query");
        return Arrays.stream(OperationType.values())
                .map(type -> new LogTypeVO(type.getCode(), type.getLabel())).toList();
    }

    /**
     * 分页查询日志，同一毫秒内的操作按日志 ID 倒序排列。
     *
     * @param queryDTO 日志筛选和分页参数
     * @return 仅含选中数量和操作摘要的分页结果
     */
    @Override
    @Transactional(readOnly = true)
    public Page<LogVO> list(LogQueryDTO queryDTO) {
        // 1. 先检查权限范围。查询时间由 MVC 按全局格式绑定，与审计表使用同一时区。
        checkAll("sys:log:query");
        LocalDateTime begin = queryDTO.getBegin();
        LocalDateTime end = queryDTO.getEnd();
        if (begin != null && end != null && !begin.isBefore(end)) {
            throw new IllegalArgumentException("开始时间须早于结束时间");
        }

        // 2. 只查审计表。操作人已被删除或权限码已停用时，仍能查到原来的操作。
        Long userId = queryDTO.getUserId() == null ? null : Long.valueOf(queryDTO.getUserId());
        Long targetId = queryDTO.getTargetId() == null ? null : Long.valueOf(queryDTO.getTargetId());
        String type = queryDTO.getOperationType();
        String target = queryDTO.getOperationTarget();
        Integer result = queryDTO.getResult() == null ? null : Integer.valueOf(queryDTO.getResult());
        Page<SysOperationLog> logs = lambdaQuery()
                .eq(userId != null, SysOperationLog::getUserId, userId)
                .eq(targetId != null, SysOperationLog::getTargetId, targetId)
                .eq(type != null, SysOperationLog::getOperationType, type)
                .eq(target != null, SysOperationLog::getOperationTarget, target)
                .eq(result != null, SysOperationLog::getResult, result)
                .ge(begin != null, SysOperationLog::getOperationTime, begin)
                .lt(end != null, SysOperationLog::getOperationTime, end)
                .orderByDesc(SysOperationLog::getOperationTime, SysOperationLog::getLogId)
                .page(new Page<>(queryDTO.getPage(), queryDTO.getPageSize()));

        // 3. 只从当前页的快照中取数量，列表不带操作参数。
        Page<LogVO> page = new Page<>(logs.getCurrent(), logs.getSize(), logs.getTotal());
        page.setRecords(logs.getRecords().stream().map(record -> {
            LogVO row = new LogVO();
            fillLog(row, record);
            row.setSelectedCount(selectedCount(snapshot(record)));
            return row;
        }).toList());
        return page;
    }

    /**
     * 查看操作详情，历史快照也要按当前允许展示的字段重新筛选。
     *
     * @param logId 操作日志 ID
     * @return 操作日志详情
     */
    @Override
    public LogDetailVO detail(Long logId) {
        checkAll("sys:log:query");
        SysOperationLog record = getById(logId);
        if (record == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }
        LogDetailVO detail = new LogDetailVO();
        fillLog(detail, record);
        detail.setOperationData(displayData(record.getOperationTarget(), snapshot(record)));
        return detail;
    }

    /**
     * 清理选中日志，清理结果由控制器上的审计切面另行记录。
     *
     * @param ids 要清理的日志 ID 列表
     */
    @Override
    @Transactional
    public void delete(List<Long> ids) {
        // 1. 与授权变更共用锁。等待期间可能已被撤权，拿到锁后重新查询操作者权限。
        adminGuard.lockRecoveryPermissions();
        grantCache.clearRequestGrants(StpUtil.getLoginIdAsLong());
        checkAll("sys:log:delete");

        // 2. 先核齐整批目标，不能按筛选条件清空日志。
        if (ids.isEmpty() || lambdaQuery().in(SysOperationLog::getLogId, ids).count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }

        // 3. 只按主键删除。实际删除数不符时回滚，不能只清掉一部分。
        if (baseMapper.deleteByIds(ids) != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "操作日志不存在");
        }
    }

    /**
     * 日志不开放仅查看或清理本人记录的权限。
     *
     * @param permission 本次查询或清理所需的权限码
     */
    private void checkAll(String permission) {
        if (authorization.dataScope(SecurityConst.ADMIN_ACCESS, permission) != DataScope.ALL) {
            throw new NotPermissionException(permission);
        }
    }

    /**
     * 读取历史参数，损坏的快照不影响同页其他记录，也不输出原文。
     *
     * @param record 操作日志
     * @return 参数对象，缺失或格式不符时返回空对象
     */
    private JsonNode snapshot(SysOperationLog record) {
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
     * 只接受审计切面产生的错误码，旧日志中的 SQL 和异常消息不展示。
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
     * 按实际选中的 ID 数量统计，只有计数的旧记录仍可显示数量。
     *
     * @param data 操作快照
     * @return 选中数量，未记录时为空
     */
    private static String selectedCount(JsonNode data) {
        JsonNode ids = data.path("ids");
        return ids.isArray() ? Integer.toString(ids.size()) : snapshotId(data.path("count"));
    }

    /**
     * 保留批量目标和自删操作人，表单只取对应模块允许的字段。
     *
     * @param target 操作目标
     * @param data 操作快照
     * @return 可展示的参数，没有匹配字段时为空对象
     */
    private static Map<String, Object> displayData(String target, JsonNode data) {
        // 1. 批量目标要保留原顺序。旧记录中的数字 ID 也统一转成字符串。
        Map<String, Object> result = new LinkedHashMap<>();
        copyIds(data, result, "ids");
        String count = selectedCount(data);
        if (count != null) {
            result.put("count", count);
        }
        String operatorId = snapshotId(data.path("operatorId"));
        if ("sys:user".equals(target) && operatorId != null) {
            result.put("operatorId", operatorId);
        }

        // 2. 同时改资料和授权时，切面会单独记录两项权限。
        JsonNode permissions = data.path("permissionCodes");
        if (permissions.isArray()) {
            List<String> codes = new ArrayList<>();
            for (JsonNode permission : permissions) {
                if (permission.isString() && GRANT_PERMISSIONS.contains(permission.stringValue())) {
                    codes.add(permission.stringValue());
                }
            }
            if (!codes.isEmpty()) {
                result.put("permissionCodes", codes);
            }
        }

        // 3. 账号表单只展示状态和角色。任何模块都不直接复制原表单或嵌套对象。
        copyForm(data, result, "statusDTO", "status");
        switch (target) {
            case "sys:user" -> {
                copyForm(data, result, "createDTO", "status", "roleIds");
                copyForm(data, result, "patchDTO", "status", "roleIds");
            }
            case "sys:role" -> {
                copyForm(data, result, "createDTO", "roleCode", "roleName", "dataScope", "status");
                copyForm(data, result, "patchDTO", "roleName", "dataScope", "status", "permissionIds", "menuIds");
            }
            case "sys:permission" -> {
                copyForm(data, result, "createDTO", "permissionCode", "permissionName", "module", "status");
                copyForm(data, result, "updateDTO", "permissionName", "module", "status");
            }
            case "sys:menu" -> {
                copyForm(data, result, "orderDTO", "parentId");
                for (String form : List.of("createDTO", "updateDTO")) {
                    copyForm(data, result, form, "menuCode", "parentId", "menuName", "menuType", "permissionId",
                            "sortOrder", "isVisible", "keepAlive", "status");
                }
            }
            case "blog:category" -> {
                copyForm(data, result, "categoryAddDTO", "categoryName", "slug", "sortOrder", "status");
                copyForm(data, result, "categoryDTO", "categoryName", "slug", "sortOrder");
            }
            case "blog:tag" -> copyForm(data, result, "tagDTO", "tagName", "slug");
            case null, default -> { }
        }
        return result;
    }

    /**
     * 按字段检查值的类型，避免允许的标量字段中夹带任意 JSON。
     *
     * @param data 操作快照
     * @param result 可展示的参数
     * @param name 切面记录的表单参数名
     * @param fields 允许展示的字段名
     */
    private static void copyForm(JsonNode data, Map<String, Object> result, String name, String... fields) {
        // 1. 历史日志中的表单可能缺失或格式不同，无法识别时忽略该表单。
        JsonNode form = data.path(name);
        if (!form.isObject()) {
            return;
        }

        // 2. 按允许展示的字段逐项核对类型，不能直接返回原始表单。
        Map<String, Object> values = new LinkedHashMap<>();
        for (String field : fields) {
            JsonNode value = form.path(field);
            switch (field) {
                case "roleIds", "permissionIds", "menuIds" -> copyIds(form, values, field);
                case "parentId", "permissionId" -> {
                    String id = snapshotId(value);
                    if (value.isNull() || id != null) {
                        values.put(field, id);
                    }
                }
                case "status", "isVisible", "keepAlive", "sortOrder" -> {
                    if (value.isIntegralNumber() && value.canConvertToInt()) {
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
            result.put(name, values);
        }
    }

    /**
     * 完整校验 ID 数组，不把夹带其他参数的数组当成有效授权或批量目标。
     *
     * @param data 操作快照或表单
     * @param result 允许展示的字段
     * @param field ID 列表字段名
     */
    private static void copyIds(JsonNode data, Map<String, Object> result, String field) {
        JsonNode items = data.path(field);
        if (!items.isArray()) {
            return;
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode item : items) {
            String id = snapshotId(item);
            if (id == null) {
                return;
            }
            ids.add(id);
        }
        result.put(field, ids);
    }

    /**
     * 检查历史快照中的正整数，排除对象、非数字文本和超长数字。
     *
     * @param value 原始字段
     * @return 十进制字符串，格式错误时为空
     */
    private static String snapshotId(JsonNode value) {
        String text = value.asString("");
        if (!SNAPSHOT_ID.matcher(text).matches() || text.length() == 19 && text.compareTo(Long.toString(Long.MAX_VALUE)) > 0) {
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
            transaction.executeWithoutResult(status -> {
                if (operationLog.getUserId() != null) {
                    operationLog.setUserId(userMapper.lockHistoryUser(operationLog.getUserId()));
                }

                // 2. 账号已删除时把用户 ID 留空，操作内容和结果仍然保留。
                save(operationLog);
            });
        } catch (RuntimeException ex) {
            log.warn("操作日志保存失败，目标={}，类型={}，异常={}", operationLog.getOperationTarget(),
                    operationLog.getOperationType(), ex.getClass().getSimpleName());
        }
    }
}
