package com.telus.visyn.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.dto.notification.UserNotificationQueryRequest;
import com.telus.visyn.model.entity.UserNotification;
import com.telus.visyn.model.vo.notification.UserNotificationVO;


/**
* @author ASUS
* @description 针对表【user_notification(用户消息通知)】的数据库操作Service
* @createDate 2026-09-12 09:08:50
*/
public interface UserNotificationService extends IService<UserNotification> {

    /**
     * 创建并持久化一条通知。
     */
    UserNotification createNotification(NotificationCreateCommand command);

    /**
     * 查询指定接收用户的通知分页。
     */
    Page<UserNotificationVO> listMyNotifications(UserNotificationQueryRequest request, Long recipientId);

    /**
     * 查询未读数量。
     */
    long countUnread(Long recipientId);

    /**
     * 将一条属于当前用户的通知标记为已读。
     */
    boolean markAsRead(Long notificationId, Long recipientId);

    /**
     * 将当前用户的全部通知标记为已读。
     */
    int markAllAsRead(Long recipientId);

    /**
     * 查询单条通知并转换为推送 VO。
     */
    UserNotificationVO getNotificationVO(Long notificationId, Long recipientId);
}
