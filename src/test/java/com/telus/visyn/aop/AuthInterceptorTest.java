package com.telus.visyn.aop;

import com.telus.visyn.annotation.AuthCheck;
import com.telus.visyn.constant.UserConstant;
import com.telus.visyn.controller.PictureController;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.model.dto.picture.PictureUploadByBatchRequest;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthInterceptorTest {

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void normalUserCannotCallBatchUpload() throws Throwable {
        Method method = PictureController.class.getMethod("uploadPictureByBatch",
                PictureUploadByBatchRequest.class, HttpServletRequest.class);
        AuthCheck authCheck = method.getAnnotation(AuthCheck.class);
        org.assertj.core.api.Assertions.assertThat(authCheck.mustRole()).isEqualTo(UserConstant.ADMIN_ROLE);

        UserService userService = mock(UserService.class);
        User normalUser = new User();
        normalUser.setUserRole("user");
        when(userService.getLoginUser(org.mockito.ArgumentMatchers.any())).thenReturn(normalUser);
        AuthInterceptor interceptor = new AuthInterceptor();
        ReflectionTestUtils.setField(interceptor, "userService", userService);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);

        assertThatThrownBy(() -> interceptor.doIntercept(joinPoint, authCheck))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(40101);
        verify(joinPoint, never()).proceed();
    }
}
