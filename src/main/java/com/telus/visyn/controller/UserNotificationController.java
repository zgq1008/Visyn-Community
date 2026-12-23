package com.telus.visyn.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.telus.visyn.common.BaseResponse;
import com.telus.visyn.common.ResultUtils;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ThrowUtils;
import com.telus.visyn.model.dto.notification.NotificationReadRequest;
import com.telus.visyn.model.dto.notification.UserNotificationQueryRequest;
import com.telus.visyn.model.entity.User;
import com.telus.visyn.model.vo.notification.UserNotificationVO;
import com.telus.visyn.service.UserNotificationService;
import com.telus.visyn.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/notification")
public class UserNotificationController {

    @Resource
    private UserNotificationService userNotificationService;

    @Resource
    private UserService userService;

    @PostMapping("/list/page")
    public BaseResponse<Page<UserNotificationVO>> listMyNotifications(
            @RequestBody UserNotificationQueryRequest queryRequest,
            HttpServletRequest request) {
        ThrowUtils.throwIf(queryRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(
                userNotificationService.listMyNotifications(queryRequest, loginUser.getId()));
    }

    @GetMapping("/unread/count")
    public BaseResponse<Long> countUnread(HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(userNotificationService.countUnread(loginUser.getId()));
    }

    @PostMapping("/read")
    public BaseResponse<Boolean> markAsRead(
            @RequestBody NotificationReadRequest readRequest,
            HttpServletRequest request) {
        ThrowUtils.throwIf(readRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(
                userNotificationService.markAsRead(readRequest.getId(), loginUser.getId()));
    }

    @PostMapping("/read/all")
    public BaseResponse<Integer> markAllAsRead(HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(userNotificationService.markAllAsRead(loginUser.getId()));
    }
}
