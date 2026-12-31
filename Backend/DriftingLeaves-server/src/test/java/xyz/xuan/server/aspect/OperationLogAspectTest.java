package xyz.xuan.server.aspect;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.common.result.ResponseResult;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.server.service.OperationLogService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * 操作日志切面测试
 */
class OperationLogAspectTest {

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final OperationLogService operationLogService = mock(OperationLogService.class);
    private final OperationLogAspect operationLogAspect = new OperationLogAspect(request, operationLogService);
    private final ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
    private final LogOperation operation = mock(LogOperation.class);

    /**
     * 验证操作失败时记录目标标识和业务异常信息
     *
     * @param expression       日志目标表达式
     * @param expectedTargetId 期望的目标标识
     * @throws Throwable 切面调用异常
     */
    @ParameterizedTest
    @CsvSource({
            "'#id',",
            "'#articleId', 9223372036854775807",
            "'#missing.id',",
            "'#articleId.',",
            "'#articleId.toString()',"
    })
    void recordBusinessFailure(String expression, String expectedTargetId) throws Throwable {
        BusinessException businessException = new BusinessException(409, "文章已移入回收站");
        when(joinPoint.proceed()).thenThrow(businessException);
        assertThatThrownBy(() -> invokeWrite(expression)).isSameAs(businessException);

        ArgumentCaptor<OperationLog> operationLogCaptor = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogService).saveOperationLog(operationLogCaptor.capture());
        OperationLog operationLog = operationLogCaptor.getValue();
        assertThat(operationLog.getUserId()).isEqualTo(7L);
        assertThat(operationLog.getIpAddress()).isEqualTo("192.0.2.10");
        assertThat(operationLog.getTargetId()).isEqualTo(expectedTargetId);
        assertThat(operationLog.getSuccess()).isZero();
        assertThat(operationLog.getFailureReason()).isEqualTo(businessException.getMessage());
    }

    /**
     * 验证日志写入失败时业务结果不变
     *
     * @throws Throwable 切面调用异常
     */
    @Test
    void preserveBusinessResultWhenLoggingFails() throws Throwable {
        doThrow(new IllegalStateException()).when(operationLogService).saveOperationLog(any());
        ResponseResult<Void> success = ResponseResult.ok();
        BusinessException failure = new BusinessException(404, "文章不存在");
        when(joinPoint.proceed()).thenReturn(success).thenThrow(failure);

        Object result = invokeWrite("#articleId");
        assertThat(result).isSameAs(success);
        assertThatThrownBy(() -> invokeWrite("#articleId")).isSameAs(failure);
        verify(operationLogService, times(2)).saveOperationLog(any());
    }

    /**
     * 验证查询请求不记录操作日志
     *
     * @throws Throwable 切面调用异常
     */
    @Test
    void skipReadRequest() throws Throwable {
        request.setMethod("GET");
        operationLogAspect.recordOperation(joinPoint, operation);
        verify(joinPoint).proceed();
        verifyNoInteractions(operationLogService);
    }

    /**
     * 模拟后台管理员对文章的写操作
     *
     * @param expression 目标标识表达式
     * @return 业务方法返回值
     * @throws Throwable 业务方法抛出的异常
     */
    private Object invokeWrite(String expression) throws Throwable {
        request.setMethod("PUT");
        request.setRemoteAddr("::ffff:192.0.2.10");
        request.addHeader("X-Forwarded-For", "192.0.2.20");
        when(operation.targetId()).thenReturn(expression);
        MethodSignature signature = mock(MethodSignature.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[]{"articleId"});
        when(joinPoint.getArgs()).thenReturn(new Object[]{Long.MAX_VALUE});

        StpLogic adminStpLogic = mock(StpLogic.class);
        when(adminStpLogic.getLoginIdAsLong()).thenReturn(7L);
        try (MockedStatic<SaManager> saManagerMock = mockStatic(SaManager.class)) {
            saManagerMock.when(() -> SaManager.getStpLogic("admin")).thenReturn(adminStpLogic);
            return operationLogAspect.recordOperation(joinPoint, operation);
        }
    }
}
