package xyz.xuan.server.aspect;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpLogic;
import xyz.xuan.server.annotation.LogOperation;
import xyz.xuan.pojo.entity.OperationLog;
import xyz.xuan.common.exception.BusinessException;
import xyz.xuan.server.service.OperationLogService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * 操作日志切面测试
 */
class OperationLogAspectTest {

    /**
     * 验证业务失败原因和异常传递
     *
     * @throws Throwable 切面调用异常
     */
    @Test
    void recordBusinessFailure() throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setRemoteAddr("::ffff:192.0.2.10");
        request.addHeader("X-Forwarded-For", "192.0.2.20");
        request.setServletPath("/admin/articles/101");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("id", "101"));
        OperationLogService operationLogService = mock(OperationLogService.class);
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        TransactionStatus transactionStatus = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        OperationLogAspect aspect = new OperationLogAspect(request, operationLogService, transactionManager);
        LogOperation operation = mock(LogOperation.class);
        when(operation.targetVariable()).thenReturn("id");
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        BusinessException failure = new BusinessException(409, "文章已移入回收站");
        when(joinPoint.proceed()).thenThrow(failure);

        StpLogic admin = mock(StpLogic.class);
        when(admin.getLoginIdAsLong()).thenReturn(7L);
        try (var session = mockStatic(SaManager.class)) {
            session.when(() -> SaManager.getStpLogic("admin")).thenReturn(admin);
            assertThatThrownBy(() -> aspect.record(joinPoint, operation)).isSameAs(failure);
        }

        verify(transactionManager).getTransaction(argThat(definition ->
                definition.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        verify(transactionManager).commit(transactionStatus);
        var captured = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogService).save(captured.capture());
        OperationLog operationLog = captured.getValue();
        assertThat(operationLog.getUserId()).isEqualTo(7L);
        assertThat(operationLog.getIpAddress()).isEqualTo("192.0.2.10");
        assertThat(operationLog.getTargetId()).isEqualTo("101");
        assertThat(operationLog.getSuccess()).isZero();
        assertThat(operationLog.getFailureReason()).isEqualTo(failure.getMessage());
    }
}
