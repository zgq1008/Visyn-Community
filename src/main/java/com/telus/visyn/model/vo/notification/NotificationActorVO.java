package com.telus.visyn.model.vo.notification;

import lombok.Data;

import java.io.Serializable;

@Data
public class NotificationActorVO implements Serializable {

    private Long id;

    private String userName;

    private String userAvatar;

    private static final long serialVersionUID = 1L;
}