package com.telus.visyn.manager.upload;

import com.qcloud.cos.exception.CosClientException;
import com.qcloud.cos.exception.CosServiceException;
import com.qcloud.cos.model.ObjectMetadata;
import com.telus.visyn.config.CosClientConfig;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ImageQualityException;
import com.telus.visyn.manager.CosManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.UUID;

@Component
@Slf4j
public class AvatarUploadManager {

    private static final long MAX_FILE_SIZE = 2L * 1024 * 1024;
    private static final long MAX_PIXELS = 16_000_000L;

    private final CosManager cosManager;
    private final String publicHost;
    private final URI publicOrigin;

    public AvatarUploadManager(
            CosManager cosManager,
            CosClientConfig cosClientConfig) {

        this.cosManager = cosManager;

        String configuredHost = cosClientConfig.getHost();
        if (configuredHost == null || configuredHost.isBlank()) {
            throw new IllegalStateException("请配置 cos.client.host");
        }

        this.publicHost = configuredHost.trim().replaceAll("/+$", "");

        try {
            this.publicOrigin = URI.create(publicHost);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("cos.client.host 格式错误", e);
        }

        if (!"https".equalsIgnoreCase(publicOrigin.getScheme())
                || publicOrigin.getHost() == null
                || publicOrigin.getRawUserInfo() != null
                || publicOrigin.getRawQuery() != null
                || publicOrigin.getRawFragment() != null
                || !publicOrigin.getRawPath().isEmpty()) {
            throw new IllegalStateException(
                    "cos.client.host 必须为不带路径的 HTTPS 图片域名");
        }
    }

    /**
     * 只保存文件并返回 URL，不修改用户资料，不创建图库记录。
     */
    public String uploadAvatar(MultipartFile file, long userId) {
        if (file == null || file.isEmpty()) {
            throw paramsError("请选择头像图片");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw paramsError("头像图片不能超过 2MB");
        }

        File tempFile = null;
        try {
            tempFile = File.createTempFile("avatar_upload_", ".tmp");
            file.transferTo(tempFile);

            // 再次检查实际落盘大小。
            if (tempFile.length() <= 0
                    || tempFile.length() > MAX_FILE_SIZE) {
                throw paramsError("头像图片大小必须大于 0 且不超过 2MB");
            }

            String format = inspectAvatar(tempFile);
            String suffix = "jpeg".equals(format) ? "jpg" : "png";
            String contentType = "jpeg".equals(format)
                    ? "image/jpeg" : "image/png";

            // 文件名和扩展名均由服务端生成。
            String key = "avatar/" + userId + "/"
                    + UUID.randomUUID() + "." + suffix;

            cosManager.putObject(key, tempFile, contentType);
            return publicHost + "/" + key;

        } catch (IOException e) {
            log.error("头像临时文件处理失败，userId={}", userId, e);
            throw new BusinessException(
                    ErrorCode.SYSTEM_ERROR, "头像上传失败");
        } catch (CosClientException e) {
            log.error("头像上传 COS 失败，userId={}", userId, e);
            throw new BusinessException(
                    ErrorCode.SYSTEM_ERROR, "头像上传失败");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile.toPath());
                } catch (IOException e) {
                    log.warn("头像临时文件清理失败", e);
                }
            }
        }
    }

    /**
     * 检查实际图片格式及是否可解码，不信任扩展名和浏览器 MIME。
     */
    private String inspectAvatar(File file) {
        try {
            ImageFileInspector.ImageMetadata metadata =
                    ImageFileInspector.inspect(file);

            String format = metadata.format();
            if (!"jpeg".equals(format) && !"png".equals(format)) {
                throw paramsError("头像仅支持 JPEG、PNG 格式");
            }

            int width = metadata.width();
            int height = metadata.height();

            if (width <= 0 || height <= 0
                    || (long) width * height > MAX_PIXELS) {
                throw paramsError("头像图片尺寸过大或无效");
            }

            // 现有 Inspector 主要检查签名和元数据，
            // 这里再实际解码，拒绝不能解析的图片。
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                throw paramsError("头像图片无法解析");
            }
            image.flush();

            return format;
        } catch (ImageQualityException | IOException e) {
            throw paramsError("头像图片格式错误或文件已损坏");
        }
    }

    /**
     * 新头像只能使用本系统中当前用户上传的头像文件。
     */
    public void validateAvatarUrl(String avatarUrl, long userId) {
        // 空字符串表示清空头像。
        if (avatarUrl.isEmpty()) {
            return;
        }

        URI uri;
        try {
            uri = URI.create(avatarUrl);
        } catch (IllegalArgumentException e) {
            throw paramsError("头像地址格式错误");
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || !publicOrigin.getHost().equalsIgnoreCase(uri.getHost())
                || publicOrigin.getPort() != uri.getPort()
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw paramsError("头像地址不合法");
        }

        String path = uri.getRawPath();
        if (path == null || !path.startsWith("/")) {
            throw paramsError("头像路径不合法");
        }

        String key = path.substring(1);

        // 仅接受 avatar/本人ID/UUID.jpg 或 UUID.png。
        // 此规则同时拒绝路径穿越和编码后的异常路径。
        String keyPattern = "avatar/" + userId
                + "/[0-9a-f]{8}(?:-[0-9a-f]{4}){3}"
                + "-[0-9a-f]{12}\\.(jpg|png)";

        if (!key.matches(keyPattern)
                || !avatarUrl.equals(publicHost + "/" + key)) {
            throw paramsError("请使用本人上传的头像图片");
        }

        try {
            ObjectMetadata metadata = cosManager.getObjectMetadata(key);
            String expectedType = key.endsWith(".png")
                    ? "image/png" : "image/jpeg";

            if (metadata.getContentLength() <= 0
                    || metadata.getContentLength() > MAX_FILE_SIZE
                    || !expectedType.equalsIgnoreCase(
                    metadata.getContentType())) {
                throw paramsError("头像文件不合法");
            }
        } catch (CosServiceException e) {
            if (e.getStatusCode() == 404) {
                throw paramsError("头像文件不存在，请重新上传");
            }

            log.error("查询头像对象失败，key={}", key, e);
            throw new BusinessException(
                    ErrorCode.SYSTEM_ERROR, "头像校验失败，请稍后重试");
        } catch (CosClientException e) {
            log.error("查询头像对象失败，key={}", key, e);
            throw new BusinessException(
                    ErrorCode.SYSTEM_ERROR, "头像校验失败，请稍后重试");
        }
    }

    private BusinessException paramsError(String message) {
        return new BusinessException(ErrorCode.PARAMS_ERROR, message);
    }
}
