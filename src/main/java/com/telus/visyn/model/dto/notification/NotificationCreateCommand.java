package com.telus.visyn.model.dto.notification;

import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.vo.notification.NotificationDataVO;
import lombok.Data;

/**
 * 业务模块创建站内通知时使用的内部命令，不作为前端请求 DTO。
 */
@Data
public class NotificationCreateCommand {

    private Long recipientId;

    private Long actorId;

    private NotificationTypeEnum type;

    private String title;

    private String content;

    private String bizType;

    private Long bizId;

    private NotificationDataVO data;

    private String dedupeKey;
}
