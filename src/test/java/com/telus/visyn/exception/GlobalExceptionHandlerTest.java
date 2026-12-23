package com.telus.visyn.exception;

import com.telus.visyn.common.BaseResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void shouldReturnBadRequestForParameterErrors() {
        ResponseEntity<BaseResponse<?>> response = handler.handleBusinessException(
                new BusinessException(ErrorCode.PARAMS_ERROR));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCode.PARAMS_ERROR.getCode());
    }

    @Test
    void shouldReturnServerErrorForOperationErrors() {
        ResponseEntity<BaseResponse<?>> response = handler.handleBusinessException(
                new BusinessException(ErrorCode.OPERATION_ERROR, "AI 扩图失败"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getMessage()).isEqualTo("AI 扩图失败");
    }
}
