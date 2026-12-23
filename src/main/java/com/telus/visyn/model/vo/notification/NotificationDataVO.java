package com.telus.visyn.model.vo.notification;

import lombok.Data;

import java.io.Serializable;

@Data
public class NotificationDataVO implements Serializable {

    /**
     * 图片名称
     */
    private String pictureName;

    /**
     * 图片缩略图
     */
    private String thumbnailUrl;

    /**
     * 审核结果：PASS、REJECT
     */
    private String reviewStatus;

    /**
     * 审核拒绝原因
     */
    private String reviewMessage;

    /**
     * 空间名称
     */
    private String spaceName;

    /**
     * 加入团队时获得的角色
     */
    private String spaceRole;

    /**
     * 角色变更前的角色
     */
    private String oldRole;

    /**
     * 角色变更后的角色
     */
    private String newRole;

    private static final long serialVersionUID = 1L;
}