package com.telus.visyn.manager.websocket;

import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.manager.auth.SpaceUserAuthManager;
import com.telus.visyn.manager.auth.model.SpaceUserPermissionConstant;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.service.PictureService;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.WebSocketHandler;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class WsHandshakeInterceptorTest {

    private WsHandshakeInterceptor interceptor;
    private UserService userService;
    private PictureService pictureService;
    private SpaceService spaceService;
    private SpaceUserAuthManager spaceUserAuthManager;
    private ServletServerHttpRequest request;
    private HttpServletRequest servletRequest;
    private ServerHttpResponse response;
    private WebSocketHandler handler;

    @BeforeEach
    void setUp() {
        interceptor = new WsHandshakeInterceptor();
        userService = mock(UserService.class);
        pictureService = mock(PictureService.class);
        spaceService = mock(SpaceService.class);
        spaceUserAuthManager = mock(SpaceUserAuthManager.class);
        request = mock(ServletServerHttpRequest.class);
        servletRequest = mock(HttpServletRequest.class);
        response = mock(ServerHttpResponse.class);
        handler = mock(WebSocketHandler.class);

        ReflectionTestUtils.setField(interceptor, "userService", userService);
        ReflectionTestUtils.setField(interceptor, "pictureService", pictureService);
        ReflectionTestUtils.setField(interceptor, "spaceService", spaceService);
        ReflectionTestUtils.setField(interceptor, "spaceUserAuthManager", spaceUserAuthManager);
        when(request.getServletRequest()).thenReturn(servletRequest);
    }

    @Test
    void unauthenticatedHandshakeReturnsUnauthorizedInsteadOfServerError() throws Exception {
        when(servletRequest.getParameter("pictureId")).thenReturn("100");
        when(userService.getLoginUser(servletRequest))
                .thenThrow(new BusinessException(ErrorCode.NOT_LOGGED_IN, "用户未登录"));

        boolean accepted = interceptor.beforeHandshake(
                request, response, handler, new HashMap<>());

        assertThat(accepted).isFalse();
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(pictureService, spaceService, spaceUserAuthManager);
    }

    @Test
    void authorizedTeamMemberCanCompleteHandshake() throws Exception {
        User user = new User();
        user.setId(7L);
        Picture picture = new Picture();
        picture.setId(100L);
        picture.setSpaceId(200L);
        Space space = new Space();
        space.setId(200L);
        space.setSpaceType(SpaceTypeEnum.TEAM.getValue());
        Map<String, Object> attributes = new HashMap<>();

        when(servletRequest.getParameter("pictureId")).thenReturn("100");
        when(userService.getLoginUser(servletRequest)).thenReturn(user);
        when(pictureService.getById("100")).thenReturn(picture);
        when(spaceService.getById(200L)).thenReturn(space);
        when(spaceUserAuthManager.getPermissionList(space, user))
                .thenReturn(List.of(SpaceUserPermissionConstant.PICTURE_EDIT));

        boolean accepted = interceptor.beforeHandshake(request, response, handler, attributes);

        assertThat(accepted).isTrue();
        assertThat(attributes)
                .containsEntry("user", user)
                .containsEntry("userId", 7L)
                .containsEntry("pictureId", 100L);
        verify(response, never()).setStatusCode(any());
    }
}
