package com.telus.visyn.util;

import cn.hutool.core.util.StrUtil;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class PictureSourceUrlUtils {

    private PictureSourceUrlUtils() {
    }

    public static String normalize(String sourceUrl) {
        if (StrUtil.isBlank(sourceUrl)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "图片来源地址为空");
        }
        try {
            URI uri = new URI(sourceUrl.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "图片来源协议不受支持");
            }
            if (uri.getUserInfo() != null || StrUtil.isBlank(uri.getHost())) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "图片来源地址无效");
            }
            // 签名 URL 的查询参数已经完成百分号编码。重新使用多参数 URI 构造器会把
            // %2B 等内容再次编码为 %252B，导致 OSS 校验签名失败。
            String asciiUrl = uri.toASCIIString();
            int fragmentIndex = asciiUrl.indexOf('#');
            return fragmentIndex >= 0 ? asciiUrl.substring(0, fragmentIndex) : asciiUrl;
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "图片来源地址无效");
        }
    }

    public static String sha256(String normalizedUrl) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(normalizedUrl.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前运行环境不支持 SHA-256", e);
        }
    }
}
