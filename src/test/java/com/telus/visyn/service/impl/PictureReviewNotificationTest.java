package com.telus.visyn.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.manager.NotificationFactory;
import com.telus.visyn.mapper.PictureMapper;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.dto.picture.PictureReviewRequest;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.enums.PictureReviewStatusEnum;
import com.telus.visyn.service.UserNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PictureReviewNotificationTest {

    private final PictureMapper pictureMapper = mock(PictureMapper.class);
    private final UserNotificationService notificationService = mock(UserNotificationService.class);
    private final PictureServiceImpl pictureService = new PictureServiceImpl();

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "picture-test"),
                Picture.class);
        ReflectionTestUtils.setField(pictureService, "baseMapper", pictureMapper);
        ReflectionTestUtils.setField(pictureService, "userNotificationService", notificationService);
        ReflectionTestUtils.setField(pictureService, "notificationFactory", new NotificationFactory());
    }

    @Test
    void shouldCreateNotificationAfterConditionalReviewUpdate() {
        Picture picture = reviewingPicture();
        when(pictureMapper.selectById(1L)).thenReturn(picture);
        when(pictureMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        PictureReviewRequest request = new PictureReviewRequest();
        request.setId(1L);
        request.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
        User reviewer = new User();
        reviewer.setId(20L);

        pictureService.doPictureReview(request, reviewer);

        ArgumentCaptor<NotificationCreateCommand> captor =
                ArgumentCaptor.forClass(NotificationCreateCommand.class);
        verify(notificationService).createNotification(captor.capture());
        assertEquals(NotificationTypeEnum.PICTURE_REVIEW_PASSED, captor.getValue().getType());
        assertEquals(10L, captor.getValue().getRecipientId());
    }

    @Test
    void shouldNotCreateNotificationWhenConcurrentReviewAlreadyWon() {
        Picture picture = reviewingPicture();
        when(pictureMapper.selectById(1L)).thenReturn(picture);
        when(pictureMapper.update(isNull(), any(Wrapper.class))).thenReturn(0);
        PictureReviewRequest request = new PictureReviewRequest();
        request.setId(1L);
        request.setReviewStatus(PictureReviewStatusEnum.REJECT.getValue());
        request.setReviewMessage("不符合规范");
        User reviewer = new User();
        reviewer.setId(20L);

        assertThrows(BusinessException.class, () -> pictureService.doPictureReview(request, reviewer));

        verify(notificationService, never()).createNotification(any());
    }

    private Picture reviewingPicture() {
        Picture picture = new Picture();
        picture.setId(1L);
        picture.setUserId(10L);
        picture.setName("测试图片");
        picture.setReviewStatus(PictureReviewStatusEnum.REVIEWING.getValue());
        return picture;
    }
}
