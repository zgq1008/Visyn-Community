package com.telus.visyn.model.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

/**
 * 图片审核状态枚举
 */
@Getter
public enum PictureReviewStatusEnum {

    REVIEWING(0, "待审核"),
    PASS(1, "通过"),
    REJECT(2, "拒绝");

    private final int value;
    private final String text;

    PictureReviewStatusEnum(int value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据value获取枚举对象
     * 若枚举类过多 采用Map缓存的方式
     * @param value 枚举值
     * @return 对应的枚举对象，如果未找到则返回null
     */
    public static PictureReviewStatusEnum getEnumValue(Integer value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (PictureReviewStatusEnum role : PictureReviewStatusEnum.values()) {
            if (role.getValue() == value) {
                return role;
            }
        }
        return null;
    }
}
