package com.telus.visyn.model.dto.user;


import lombok.Data;

import java.io.Serializable;

/**
 * 用户创建请求 DTO
 */
@Data
public class UserAddRequest implements Serializable {
    /**
     * 用户昵称
     */
    private String UserName;
    /**
     * 账号
     */
    private String userAccount;
    /** 管理员为此账号设置的初始密码。 */
    @lombok.ToString.Exclude
    private String userPassword;
    /**
     * 用户头像
     */
    private String userAvatar;
    /**
     * 用户简介
     */
    private String userProfile;
    /**
     * 用户角色
     */
    private String userRole;

    private static final long serialVersionUID = 1L;
}
