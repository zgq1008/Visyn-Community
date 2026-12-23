package com.telus.visyn.model.dto.notification;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户查看消息通知请求参数
 * 前端只传递分页和过滤条件，后端根据用户 ID 查询消息通知
 */
@Data
public class UserNotificationQueryRequest implements Serializable {
    /**
     * 当前页
     */
    private int current = 1;

    /**
     * 每页数量
     */
    private int pageSize = 20;

    /**
     * 消息类型，为空表示全部
     */
    private String type;

    /**
     * 是否已读：0-未读，1-已读，为空表示全部
     */
    private Integer isRead;

    private static final long serialVersionUID = 1L;
}
