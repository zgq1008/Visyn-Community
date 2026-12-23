package com.telus.visyn.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.Date;
import lombok.Data;

/**
 * 用户消息通知
 * @TableName user_notification
 */
@TableName(value ="user_notification")
@Data
public class UserNotification {
    /**
     * 消息 ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 接收用户 ID
     */
    private Long recipientId;

    /**
     * 触发消息的用户 ID，系统消息可为空
     */
    private Long actorId;

    /**
     * 消息类型
     */
    private String type;

    /**
     * 标题快照
     */
    private String title;

    /**
     * 内容快照
     */
    private String content;

    /**
     * 业务对象类型，如 PICTURE、SPACE
     */
    private String bizType;

    /**
     * 业务对象 ID，如图片 ID 或空间 ID
     */
    private Long bizId;

    /**
     * 扩展信息 JSON 字符串。
     * 由业务层负责在该字段与通知数据对象之间进行序列化和反序列化。
     */
    private String dataJson;

    /**
     * 是否已读：0-未读；1-已读
     */
    private Integer isRead;

    /**
     * 阅读时间
     */
    private Date readTime;

    /**
     * 幂等键，同一接收用户内防止重复消息
     */
    private String dedupeKey;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 逻辑删除：0-未删除；1-已删除
     */
    @TableLogic
    private Integer isDelete;
}
