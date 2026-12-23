package com.telus.visyn.model.enums;

import lombok.Getter;

import java.util.Arrays;

/**
 * 消息类型枚举
 */
@Getter
public enum NotificationTypeEnum {
    PICTURE_REVIEW_PASSED("PICTURE_REVIEW_PASSED", "图片审核通过"),
    PICTURE_REVIEW_REJECTED("PICTURE_REVIEW_REJECTED", "图片审核拒绝"),
    TEAM_MEMBER_INVITED("TEAM_MEMBER_INVITED", "成为团队成员"),
    TEAM_MEMBER_REMOVED("TEAM_MEMBER_REMOVED", "被移出团队"),
    TEAM_MEMBER_ROLE_CHANGED("TEAM_MEMBER_ROLE_CHANGED", "团队成员角色变更");

    /**
     * 持久化到 user_notification.type 的稳定值。
     */
    private final String value;

    private final String text;

    NotificationTypeEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据数据库中保存的 value 获取枚举对象。
     */
    public static NotificationTypeEnum getEnumByValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return Arrays.stream(values())
                .filter(type -> type.value.equals(value))
                .findFirst()
                .orElse(null);
    }

}
