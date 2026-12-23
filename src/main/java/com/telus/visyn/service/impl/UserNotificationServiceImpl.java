package com.telus.visyn.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.telus.visyn.event.NotificationCreatedEvent;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.mapper.UserNotificationMapper;
import com.telus.visyn.model.dto.notification.NotificationCreateCommand;
import com.telus.visyn.model.dto.notification.UserNotificationQueryRequest;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.entity.UserNotification;
import com.telus.visyn.model.enums.NotificationTypeEnum;
import com.telus.visyn.model.vo.notification.NotificationActorVO;
import com.telus.visyn.model.vo.notification.NotificationDataVO;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import com.telus.visyn.service.UserNotificationService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UserNotificationServiceImpl extends ServiceImpl<UserNotificationMapper, UserNotification>
        implements UserNotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private UserService userService;

    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserNotification createNotification(NotificationCreateCommand command) {
        ThrowUtils.throwIf(command == null, ErrorCode.PARAMS_ERROR, "通知创建参数不能为空");
        ThrowUtils.throwIf(command.getRecipientId() == null || command.getRecipientId() <= 0,
                ErrorCode.PARAMS_ERROR, "通知接收用户不能为空");
        ThrowUtils.throwIf(command.getType() == null, ErrorCode.PARAMS_ERROR, "通知类型不能为空");
        ThrowUtils.throwIf(StrUtil.isBlank(command.getTitle()), ErrorCode.PARAMS_ERROR, "通知标题不能为空");
        ThrowUtils.throwIf(command.getTitle().length() > 255, ErrorCode.PARAMS_ERROR, "通知标题过长");

        Date now = new Date();
        UserNotification notification = new UserNotification();
        notification.setRecipientId(command.getRecipientId());//设置接收者ID
        notification.setActorId(command.getActorId());//设置触发者ID
        notification.setType(command.getType().getValue());
        notification.setTitle(command.getTitle());
        notification.setContent(command.getContent());
        notification.setBizType(command.getBizType());//设置业务类型
        notification.setBizId(command.getBizId());
        notification.setDataJson(command.getData() == null ? null : JSONUtil.toJsonStr(command.getData()));
        notification.setIsRead(0);
        notification.setDedupeKey(StrUtil.blankToDefault(command.getDedupeKey(), null));
        notification.setCreateTime(now);
        notification.setUpdateTime(now);
        notification.setIsDelete(0);

        boolean saved = this.save(notification);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "通知创建失败");

        applicationEventPublisher.publishEvent(new NotificationCreatedEvent(
                notification.getId(),
                notification.getRecipientId(),
                notification.getType(),
                notification.getCreateTime()
        ));
        return notification;
    }

    @Override
    public Page<UserNotificationVO> listMyNotifications(UserNotificationQueryRequest request, Long recipientId) {
        validateRecipientId(recipientId);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "查询参数不能为空");
        ThrowUtils.throwIf(request.getCurrent() <= 0, ErrorCode.PARAMS_ERROR, "页码必须大于 0");
        ThrowUtils.throwIf(request.getPageSize() <= 0 || request.getPageSize() > MAX_PAGE_SIZE,
                ErrorCode.PARAMS_ERROR, "每页数量必须在 1 到 50 之间");
        ThrowUtils.throwIf(request.getIsRead() != null
                        && request.getIsRead() != 0
                        && request.getIsRead() != 1,
                ErrorCode.PARAMS_ERROR, "已读状态只能为 0 或 1");

        String type = StrUtil.trim(request.getType());
        if (StrUtil.isNotBlank(type) && NotificationTypeEnum.getEnumByValue(type) == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "通知类型不存在");
        }

        Page<UserNotification> entityPage = this.page(
                new Page<>(request.getCurrent(), request.getPageSize()),
                Wrappers.<UserNotification>lambdaQuery()
                        .eq(UserNotification::getRecipientId, recipientId)
                        .eq(request.getIsRead() != null, UserNotification::getIsRead, request.getIsRead())
                        .eq(StrUtil.isNotBlank(type), UserNotification::getType, type)
                        .orderByDesc(UserNotification::getCreateTime)
                        .orderByDesc(UserNotification::getId)
        );

        Page<UserNotificationVO> voPage = new Page<>(
                entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        voPage.setRecords(convertToVOList(entityPage.getRecords()));
        return voPage;
    }

    @Override
    public long countUnread(Long recipientId) {
        validateRecipientId(recipientId);
        return this.lambdaQuery()
                .eq(UserNotification::getRecipientId, recipientId)
                .eq(UserNotification::getIsRead, 0)
                .count();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean markAsRead(Long notificationId, Long recipientId) {
        validateRecipientId(recipientId);
        ThrowUtils.throwIf(notificationId == null || notificationId <= 0,
                ErrorCode.PARAMS_ERROR, "通知 ID 不合法");

        boolean updated = this.lambdaUpdate()
                .eq(UserNotification::getId, notificationId)
                .eq(UserNotification::getRecipientId, recipientId)
                .eq(UserNotification::getIsRead, 0)
                .set(UserNotification::getIsRead, 1)
                .set(UserNotification::getReadTime, new Date())
                .update();
        if (updated) {
            return true;
        }

        boolean exists = this.lambdaQuery()
                .eq(UserNotification::getId, notificationId)
                .eq(UserNotification::getRecipientId, recipientId)
                .exists();
        ThrowUtils.throwIf(!exists, ErrorCode.NOT_FOUND_ERROR, "通知不存在");
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markAllAsRead(Long recipientId) {
        validateRecipientId(recipientId);
        return this.baseMapper.update(null,
                Wrappers.<UserNotification>lambdaUpdate()
                        .eq(UserNotification::getRecipientId, recipientId)
                        .eq(UserNotification::getIsRead, 0)
                        .set(UserNotification::getIsRead, 1)
                        .set(UserNotification::getReadTime, new Date()));
    }

    @Override
    public UserNotificationVO getNotificationVO(Long notificationId, Long recipientId) {
        validateRecipientId(recipientId);
        if (notificationId == null || notificationId <= 0) {
            return null;
        }
        UserNotification notification = this.lambdaQuery()
                .eq(UserNotification::getId, notificationId)
                .eq(UserNotification::getRecipientId, recipientId)
                .one();
        if (notification == null) {
            return null;
        }
        Map<Long, User> actorMap = loadActorMap(Collections.singletonList(notification));
        return convertToVO(notification, actorMap);
    }

    private List<UserNotificationVO> convertToVOList(List<UserNotification> notifications) {
        if (CollUtil.isEmpty(notifications)) {
            return Collections.emptyList();
        }
        Map<Long, User> actorMap = loadActorMap(notifications);
        return notifications.stream()
                .map(notification -> convertToVO(notification, actorMap))
                .collect(Collectors.toList());
    }

    private Map<Long, User> loadActorMap(List<UserNotification> notifications) {
        Set<Long> actorIds = notifications.stream()
                .map(UserNotification::getActorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (actorIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userService.listByIds(actorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (first, ignored) -> first));
    }

    private UserNotificationVO convertToVO(UserNotification notification, Map<Long, User> actorMap) {
        UserNotificationVO vo = new UserNotificationVO();
        vo.setId(notification.getId());
        vo.setType(notification.getType());
        NotificationTypeEnum typeEnum = NotificationTypeEnum.getEnumByValue(notification.getType());
        vo.setTypeText(typeEnum == null ? "未知消息" : typeEnum.getText());
        vo.setTitle(notification.getTitle());
        vo.setContent(notification.getContent());
        vo.setBizType(notification.getBizType());
        vo.setBizId(notification.getBizId());
        vo.setIsRead(Objects.equals(notification.getIsRead(), 1));
        vo.setReadTime(notification.getReadTime());
        vo.setCreateTime(notification.getCreateTime());

        if (StrUtil.isNotBlank(notification.getDataJson())) {
            try {
                vo.setData(JSONUtil.toBean(notification.getDataJson(), NotificationDataVO.class));
            } catch (RuntimeException e) {
                log.warn("通知扩展数据解析失败，notificationId={}", notification.getId(), e);
            }
        }

        User actor = actorMap.get(notification.getActorId());
        if (actor != null) {
            NotificationActorVO actorVO = new NotificationActorVO();
            actorVO.setId(actor.getId());
            actorVO.setUserName(actor.getUserName());
            actorVO.setUserAvatar(actor.getUserAvatar());
            vo.setActor(actorVO);
        }
        return vo;
    }

    private void validateRecipientId(Long recipientId) {
        ThrowUtils.throwIf(recipientId == null || recipientId <= 0,
                ErrorCode.NO_AUTH_ERROR, "用户未登录");
    }
}
