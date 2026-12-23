package com.telus.visyn.service.impl;

import com.telus.visyn.manager.NotificationFactory;
import com.telus.visyn.mapper.SpaceUserMapper;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.dto.spaceuser.SpaceUserAddRequest;
import com.telus.visyn.model.entity.Space;
import com.telus.visyn.model.entity.SpaceUser;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.enums.SpaceRoleEnum;
import com.telus.visyn.model.enums.SpaceTypeEnum;
import com.telus.visyn.service.SpaceService;
import com.telus.visyn.service.UserNotificationService;
import com.telus.visyn.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpaceUserNotificationTest {

    private final SpaceUserMapper spaceUserMapper = mock(SpaceUserMapper.class);
    private final UserService userService = mock(UserService.class);
    private final SpaceService spaceService = mock(SpaceService.class);
    private final UserNotificationService notificationService = mock(UserNotificationService.class);
    private final SpaceUserServiceImpl spaceUserService = new SpaceUserServiceImpl();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(spaceUserService, "baseMapper", spaceUserMapper);
        ReflectionTestUtils.setField(spaceUserService, "userService", userService);
        ReflectionTestUtils.setField(spaceUserService, "spaceService", spaceService);
        ReflectionTestUtils.setField(spaceUserService, "userNotificationService", notificationService);
        ReflectionTestUtils.setField(spaceUserService, "notificationFactory", new NotificationFactory());
    }

    @Test
    void shouldCreateNotificationAfterAddingTeamMember() {
        User targetUser = new User();
        targetUser.setId(30L);
        Space teamSpace = new Space();
        teamSpace.setId(40L);
        teamSpace.setSpaceName("设计团队");
        teamSpace.setSpaceType(SpaceTypeEnum.TEAM.getValue());
        when(userService.getById(30L)).thenReturn(targetUser);
        when(spaceService.getById(40L)).thenReturn(teamSpace);
        when(spaceUserMapper.insert(any(SpaceUser.class))).thenAnswer(invocation -> {
            SpaceUser member = invocation.getArgument(0);
            member.setId(50L);
            return 1;
        });
        SpaceUserAddRequest request = new SpaceUserAddRequest();
        request.setSpaceId(40L);
        request.setUserId(30L);
        request.setSpaceRole(SpaceRoleEnum.EDITOR.getValue());
        User operator = new User();
        operator.setId(20L);

        long memberId = spaceUserService.addSpaceUser(request, operator);

        assertEquals(50L, memberId);
        ArgumentCaptor<NotificationCreateCommand> captor =
                ArgumentCaptor.forClass(NotificationCreateCommand.class);
        verify(notificationService).createNotification(captor.capture());
        assertEquals(NotificationTypeEnum.TEAM_MEMBER_INVITED, captor.getValue().getType());
        assertEquals(30L, captor.getValue().getRecipientId());
        assertEquals("editor", captor.getValue().getData().getSpaceRole());
    }
}
