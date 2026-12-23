package com.telus.visyn.model.dto.user;


import lombok.Data;

import java.io.Serializable;

/**
 * 用户注册请求 DTO
 */
@Data
public class UserRegisterRequest implements Serializable {
    /**
     * 序列化版本号
     */
    private static final long serialVersionUID = -4755510371058180654L;
    /**
     * 用户账号
     */
    private String userAccount;
    /**
     * 用户密码
     */
    private String userPassword;
    /**
     * 确认密码
     */
    private String checkPassword;

}
