package com.telus.visyn.manager;

import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.entity.Picture;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.enums.PictureReviewStatusEnum;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationFactoryTest {

    private final NotificationFactory factory = new NotificationFactory();

    @Test
    void shouldCreateRejectedPictureNotificationWithReason() {
        Picture picture = new Picture();
        picture.setId(100L);
        picture.setUserId(200L);
        picture.setName("测试图片");
        picture.setThumbnailUrl("https://example.com/thumb.jpg");
        User reviewer = new User();
        reviewer.setId(300L);

        NotificationCreateCommand command = factory.pictureReview(
                picture,
                reviewer,
                PictureReviewStatusEnum.REJECT,
                "内容不符合规范",
                new Date(1_000L));

        assertEquals(NotificationTypeEnum.PICTURE_REVIEW_REJECTED, command.getType());
        assertEquals(200L, command.getRecipientId());
        assertEquals(300L, command.getActorId());
        assertEquals("PICTURE", command.getBizType());
        assertEquals(100L, command.getBizId());
        assertEquals("REJECT", command.getData().getReviewStatus());
        assertEquals("内容不符合规范", command.getData().getReviewMessage());
        assertTrue(command.getContent().contains("内容不符合规范"));
    }
}
