package com.telus.visyn.manager.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.telus.visyn.manager.websocket.model.PictureEditRequestMessage;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.UserVO;
import com.telus.visyn.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PictureEditHandlerTest {
    private PictureEditHandler handler;
    private final ObjectMapper mapper = new ObjectMapper();
    private static final Long PICTURE = 2096506980875984897L;

    @BeforeEach
    void setup() {
        handler = new PictureEditHandler();
        UserService users = mock(UserService.class);
        when(users.getUserVO(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            UserVO vo = new UserVO();
            vo.setId(user.getId());
            vo.setUserName(user.getUserName());
            return vo;
        });
        ReflectionTestUtils.setField(handler, "userService", users);
    }

    private record Client(WebSocketSession session, User user, List<JsonNode> messages) {}
    private Client connect(String sessionId, Long userId) throws Exception {
        User user = new User();
        user.setId(userId);
        user.setUserName(sessionId);
        WebSocketSession session = mock(WebSocketSession.class);
        List<JsonNode> messages = new ArrayList<>();
        when(session.getId()).thenReturn(sessionId);
        when(session.isOpen()).thenReturn(true);
        when(session.getAttributes()).thenReturn(Map.of("user", user, "pictureId", PICTURE));
        doAnswer(invocation -> {
            TextMessage message = invocation.getArgument(0);
            messages.add(mapper.readTree(message.getPayload()));
            return null;
        }).when(session).sendMessage(any());
        handler.afterConnectionEstablished(session);
        return new Client(session, user, messages);
    }

    private void enter(Client client) throws Exception {
        handler.handleEnterEditMessage(new PictureEditRequestMessage(), client.session, client.user, PICTURE);
    }
    private void exit(Client client) {
        handler.handleExitEditMessage(new PictureEditRequestMessage(), client.session, client.user, PICTURE);
    }
    private JsonNode last(Client client, String type) {
        return client.messages.stream().filter(msg -> type.equals(msg.path("type").asText()))
                .reduce((a, b) -> b).orElseThrow();
    }

    @Test
    void connectDoesNotAcquireAndNewcomerReceivesActualOwner() throws Exception {
        Client a = connect("A", 2096506980875984898L);
        assertThat(last(a, "EDIT_STATE").path("user").isNull()
                || last(a, "EDIT_STATE").path("user").isMissingNode()).isTrue();
        assertThat(a.messages).noneMatch(msg -> "ENTER_EDIT".equals(msg.path("type").asText()));
        enter(a);
        Client b = connect("B", 2096506980875984899L);
        assertThat(last(b, "EDIT_STATE").path("user").path("id").asText()).isEqualTo(a.user.getId().toString());
        enter(b);
        assertThat(last(b, "ERROR").path("message").asText()).contains("已有用户");
        assertThat(last(b, "EDIT_STATE").path("user").path("id").asText()).isEqualTo(a.user.getId().toString());
    }

    @Test
    void exitBroadcastsAndNextUserCanAcquireWithoutReconnect() throws Exception {
        Client a = connect("A", 1L);
        Client b = connect("B", 2L);
        enter(a);
        exit(a);
        assertThat(last(a, "EXIT_EDIT").path("user").path("id").asText()).isEqualTo("1");
        assertThat(last(b, "EXIT_EDIT").path("user").path("id").asText()).isEqualTo("1");
        enter(b);
        assertThat(last(a, "ENTER_EDIT").path("user").path("id").asText()).isEqualTo("2");
    }

    @Test
    void competingRequestsHaveExactlyOneWinner() throws Exception {
        Client a = connect("A", 1L);
        Client b = connect("B", 2L);
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> { start.await(); enter(a); return null; });
            var second = executor.submit(() -> { start.await(); enter(b); return null; });
            start.countDown();
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            assertThat(a.messages.stream().filter(msg -> "ENTER_EDIT".equals(msg.path("type").asText())).count())
                    .isEqualTo(1);
            assertThat(last(a, "ENTER_EDIT").path("user").path("id"))
                    .isEqualTo(last(b, "ENTER_EDIT").path("user").path("id"));
        } finally { executor.shutdownNow(); }
    }

    @Test
    void closingAnotherTabOfSameUserDoesNotReleaseOwnersLock() throws Exception {
        Client a = connect("A", 1L);
        enter(a);
        Client otherTab = connect("other", 1L);
        handler.afterConnectionClosed(otherTab.session, CloseStatus.NORMAL);
        Client b = connect("B", 2L);
        enter(b);
        assertThat(last(b, "EDIT_STATE").path("user").path("id").asText()).isEqualTo("1");
    }

    @Test
    void validRotationIsBroadcastToObserver() throws Exception {
        Client a = connect("A", 1L);
        Client b = connect("B", 2L);
        enter(a);
        PictureEditRequestMessage action = new PictureEditRequestMessage();
        action.setEditAction("ROTATE_LEFT");
        handler.handleEditActionMessage(action, a.session, a.user, PICTURE);
        assertThat(last(b, "EDIT_ACTION").path("editAction").asText()).isEqualTo("ROTATE_LEFT");
    }
}
