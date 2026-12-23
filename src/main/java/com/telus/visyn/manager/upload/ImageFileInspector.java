package com.telus.visyn.manager.upload;

import com.telus.visyn.exception.ImageQualityException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

final class ImageFileInspector {

    private static final Set<String> ALLOWED_FORMATS = Set.of("jpeg", "png", "webp");

    private ImageFileInspector() {
    }

    static ImageMetadata inspect(File file) {
        String magicFormat = detectFormat(file);
        if (!ALLOWED_FORMATS.contains(magicFormat)) {
            throw new ImageQualityException("图片格式不受支持");
        }
        if ("webp".equals(magicFormat)) {
            return inspectWebp(file);
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(file)) {
            if (input == null) {
                throw new ImageQualityException("图片无法解析");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ImageQualityException("图片无法解析");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                String readerFormat = reader.getFormatName().toLowerCase(Locale.ROOT);
                if ("jpg".equals(readerFormat)) {
                    readerFormat = "jpeg";
                }
                if (!magicFormat.equals(readerFormat)) {
                    throw new ImageQualityException("图片内容与格式不一致");
                }
                return new ImageMetadata(reader.getWidth(0), reader.getHeight(0), magicFormat);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IndexOutOfBoundsException e) {
            throw new ImageQualityException("图片无法解析", e);
        }
    }

    private static String detectFormat(File file) {
        byte[] header = new byte[12];
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            if (input.read(header) < header.length) {
                throw new ImageQualityException("图片文件不完整");
            }
        } catch (IOException e) {
            throw new ImageQualityException("图片无法解析", e);
        }
        if ((header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8 && (header[2] & 0xff) == 0xff) {
            return "jpeg";
        }
        if ((header[0] & 0xff) == 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G'
                && header[4] == 0x0d && header[5] == 0x0a && header[6] == 0x1a && header[7] == 0x0a) {
            return "png";
        }
        if (header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return "webp";
        }
        return "unknown";
    }

    private static ImageMetadata inspectWebp(File file) {
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            input.seek(12);
            byte[] chunkType = new byte[4];
            input.readFully(chunkType);
            String type = new String(chunkType, StandardCharsets.US_ASCII);
            input.skipBytes(4);
            if ("VP8X".equals(type)) {
                input.skipBytes(4);
                return validWebpSize(readLittleEndian24(input) + 1, readLittleEndian24(input) + 1);
            }
            if ("VP8L".equals(type)) {
                if (input.readUnsignedByte() != 0x2f) {
                    throw new ImageQualityException("WebP 图片无法解析");
                }
                int bits = readLittleEndian32(input);
                return validWebpSize((bits & 0x3fff) + 1, ((bits >>> 14) & 0x3fff) + 1);
            }
            if ("VP8 ".equals(type)) {
                input.skipBytes(6);
                if (input.readUnsignedByte() != 0x9d || input.readUnsignedByte() != 0x01
                        || input.readUnsignedByte() != 0x2a) {
                    throw new ImageQualityException("WebP 图片无法解析");
                }
                return validWebpSize(readLittleEndian16(input) & 0x3fff,
                        readLittleEndian16(input) & 0x3fff);
            }
            throw new ImageQualityException("WebP 图片无法解析");
        } catch (IOException e) {
            throw new ImageQualityException("WebP 图片无法解析", e);
        }
    }

    private static ImageMetadata validWebpSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new ImageQualityException("WebP 图片尺寸无效");
        }
        return new ImageMetadata(width, height, "webp");
    }

    private static int readLittleEndian16(RandomAccessFile input) throws IOException {
        return input.readUnsignedByte() | (input.readUnsignedByte() << 8);
    }

    private static int readLittleEndian24(RandomAccessFile input) throws IOException {
        return input.readUnsignedByte() | (input.readUnsignedByte() << 8) | (input.readUnsignedByte() << 16);
    }

    private static int readLittleEndian32(RandomAccessFile input) throws IOException {
        return input.readUnsignedByte() | (input.readUnsignedByte() << 8)
                | (input.readUnsignedByte() << 16) | (input.readUnsignedByte() << 24);
    }

    record ImageMetadata(int width, int height, String format) {
    }
}
