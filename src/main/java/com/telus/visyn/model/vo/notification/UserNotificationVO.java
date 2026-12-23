package com.telus.visyn.model.vo.notification;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class UserNotificationVO implements Serializable {

    /**
     * 消息 ID
     */
    private Long id;

    /**
     * 消息类型枚举值
     */
    private String type;

    /**
     * 消息类型中文名称
     */
    private String typeText;

    /**
     * 标题
     */
    private String title;

    /**
     * 内容
     */
    private String content;

    /**
     * 业务对象类型：PICTURE、SPACE
     */
    private String bizType;

    /**
     * 业务对象 ID
     */
    private Long bizId;

    /**
     * 不同消息类型的扩展数据
     */
    private NotificationDataVO data;

    /**
     * 是否已读
     */
    private Boolean isRead;

    /**
     * 阅读时间
     */
    private Date readTime;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 操作者简要信息，系统消息可为空
     */
    private NotificationActorVO actor;

    private static final long serialVersionUID = 1L;
}