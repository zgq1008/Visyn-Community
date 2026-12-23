package com.telus.visyn.manager.upload;

import cn.hutool.core.util.StrUtil;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.exception.ImageQualityException;
import com.telus.visyn.model.dto.file.RemotePictureSource;
import com.telus.visyn.util.PictureSourceUrlUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.Inet6Address;
import java.net.URI;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * URL 图片上传处理类。所有跳转目标都会重新执行 SSRF 校验。
 */
@Service
@Slf4j
public class UrlPictureUpload extends PictureUploadTemplate {

    static final int CONNECT_TIMEOUT_MILLIS = 5_000;
    static final int READ_TIMEOUT_MILLIS = 10_000;
    static final int MAX_REDIRECTS = 3;
    static final long MAX_DOWNLOAD_BYTES = 10L * 1024 * 1024;
    static final int MAX_ERROR_BODY_BYTES = 2_048;
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp");

    @Override
    protected void validPicture(Object inputSource) {
        RemotePictureSource source = toSource(inputSource);
        PictureSourceUrlUtils.normalize(source.getUrl());
        if ((source.getMinWidth() != null && source.getMinWidth() <= 0)
                || (source.getMinHeight() != null && source.getMinHeight() <= 0)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "最小图片尺寸必须大于 0");
        }
    }

    @Override
    protected String getOriginalFilename(Object inputSource) {
        URI uri = URI.create(toSource(inputSource).getUrl());
        String path = uri.getPath();
        if (StrUtil.isBlank(path) || path.endsWith("/")) {
            return "remote-image";
        }
        String name = path.substring(path.lastIndexOf('/') + 1);
        return StrUtil.isBlank(name) ? "remote-image" : name;
    }

    @Override
    protected void processFile(Object inputSource, File file) throws IOException {
        URI current = URI.create(PictureSourceUrlUtils.normalize(toSource(inputSource).getUrl()));
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            validatePublicTarget(current);
            HttpURLConnection connection = open(current.toURL());
            try {
                int status = connection.getResponseCode();
                if (isRedirect(status)) {
                    if (redirectCount == MAX_REDIRECTS) {
                        throw new BusinessException(ErrorCode.OPERATION_ERROR, "远程图片重定向次数过多");
                    }
                    String location = connection.getHeaderField("Location");
                    if (StrUtil.isBlank(location)) {
                        throw new BusinessException(ErrorCode.OPERATION_ERROR, "远程图片重定向无效");
                    }
                    current = current.resolve(location);
                    continue;
                }
                if (status < 200 || status >= 300) {
                    String errorBody = readErrorBody(connection);
                    log.warn("远程图片响应失败，status={}, host={}, response={}",
                            status, current.getHost(), errorBody);
                    throw new BusinessException(ErrorCode.OPERATION_ERROR,
                            "远程图片响应失败（HTTP " + status + "）");
                }
                validateHeaders(connection);
                downloadBounded(connection, file);
                return;
            } finally {
                connection.disconnect();
            }
        }
        throw new BusinessException(ErrorCode.OPERATION_ERROR, "远程图片下载失败");
    }

    @Override
    protected void validateProcessedFile(Object inputSource, File file) {
        if (file.length() <= 0 || file.length() > MAX_DOWNLOAD_BYTES) {
            throw new ImageQualityException("图片文件大小不符合要求");
        }
        ImageFileInspector.ImageMetadata metadata = ImageFileInspector.inspect(file);
        RemotePictureSource source = toSource(inputSource);
        if (source.getMinWidth() != null && metadata.width() < source.getMinWidth()) {
            throw new ImageQualityException("图片宽度低于最小要求");
        }
        if (source.getMinHeight() != null && metadata.height() < source.getMinHeight()) {
            throw new ImageQualityException("图片高度低于最小要求");
        }
    }

    @Override
    protected String getFileSuffix(Object inputSource, String originalFilename, File file) {
        String format = ImageFileInspector.inspect(file).format();
        return "jpeg".equals(format) ? "jpg" : format;
    }

    private HttpURLConnection open(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
        connection.setReadTimeout(READ_TIMEOUT_MILLIS);
        connection.setRequestMethod("GET");
        connection.setRequestProperty("User-Agent", "Visyn-Image-Importer/1.0");
        connection.setRequestProperty("Accept", "image/jpeg,image/png,image/webp");
        return connection;
    }

    private void validateHeaders(HttpURLConnection connection) {
        String contentType = connection.getContentType();
        if (StrUtil.isBlank(contentType)) {
            throw new ImageQualityException("远程资源未返回图片类型");
        }
        String normalizedType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.contains(normalizedType)) {
            throw new ImageQualityException("远程资源类型不受支持");
        }
        long contentLength = connection.getContentLengthLong();
        if (contentLength > MAX_DOWNLOAD_BYTES) {
            throw new ImageQualityException("图片文件过大");
        }
    }

    private void downloadBounded(HttpURLConnection connection, File file) throws IOException {
        long total = 0;
        byte[] buffer = new byte[8192];
        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(file))) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_DOWNLOAD_BYTES) {
                    throw new ImageQualityException("图片文件过大");
                }
                output.write(buffer, 0, read);
            }
        }
    }

    private String readErrorBody(HttpURLConnection connection) {
        InputStream errorStream = connection.getErrorStream();
        if (errorStream == null) {
            return "<empty>";
        }
        try (InputStream input = errorStream) {
            byte[] bytes = input.readNBytes(MAX_ERROR_BODY_BYTES);
            return new String(bytes, StandardCharsets.UTF_8)
                    .replace('\r', ' ')
                    .replace('\n', ' ')
                    .trim();
        } catch (IOException e) {
            return "<unreadable>";
        }
    }

    private void validatePublicTarget(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "禁止访问该远程地址");
        }
        String host = uri.getHost();
        if (StrUtil.isBlank(host) || "localhost".equalsIgnoreCase(host)
                || "metadata.google.internal".equalsIgnoreCase(host)) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "禁止访问该远程地址");
        }
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (isBlockedAddress(address)) {
                    throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "禁止访问该远程地址");
                }
            }
        } catch (UnknownHostException e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "远程图片域名无法解析");
        }
    }

    private boolean isBlockedAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        if (address instanceof Inet4Address) {
            byte[] bytes = address.getAddress();
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first == 0 || first == 127 || (first == 100 && second >= 64 && second <= 127)
                    || (first == 169 && second == 254) || first >= 224;
        }
        if (address instanceof Inet6Address) {
            byte[] bytes = address.getAddress();
            // fc00::/7 IPv6 Unique Local Address。
            return (bytes[0] & 0xfe) == 0xfc;
        }
        return false;
    }

    private boolean isRedirect(int status) {
        return status == HttpURLConnection.HTTP_MOVED_PERM
                || status == HttpURLConnection.HTTP_MOVED_TEMP
                || status == HttpURLConnection.HTTP_SEE_OTHER
                || status == 307 || status == 308;
    }

    private RemotePictureSource toSource(Object inputSource) {
        if (inputSource instanceof RemotePictureSource source) {
            return source;
        }
        if (inputSource instanceof String url) {
            return new RemotePictureSource(url, null, null);
        }
        throw new BusinessException(ErrorCode.PARAMS_ERROR, "远程图片参数无效");
    }
}
