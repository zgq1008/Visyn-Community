package com.telus.visyn.service.impl;

import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserServiceImplAuthenticationTest {

    @Test
    void missingSessionUsesNotLoggedInErrorCode() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getSession(false)).thenReturn(null);

        assertThatThrownBy(() -> new UserServiceImpl().getLoginUser(request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getCode()).isEqualTo(ErrorCode.NOT_LOGGED_IN.getCode()));
    }
}
