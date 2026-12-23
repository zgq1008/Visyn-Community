package com.telus.visyn.manager.upload;

import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ImageQualityException;
import com.telus.visyn.model.dto.file.RemotePictureSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlPictureUploadSecurityTest {

    private Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        tempDir = Path.of("target", "test-files", "url-picture-upload");
        Files.createDirectories(tempDir);
    }

    @Test
    void blocksLoopbackAddressBeforeDownload() {
        UrlPictureUpload upload = new UrlPictureUpload();
        File target = tempDir.resolve("blocked.tmp").toFile();

        assertThatThrownBy(() -> upload.processFile(
                new RemotePictureSource("http://127.0.0.1/private.png", null, null), target))
                .isInstanceOf(BusinessException.class)
                .extracting("code")
                .isEqualTo(40300);
    }

    @Test
    void rejectsImageBelowMinimumDimensions() throws Exception {
        UrlPictureUpload upload = new UrlPictureUpload();
        File imageFile = tempDir.resolve("small.png").toFile();
        ImageIO.write(new BufferedImage(100, 80, BufferedImage.TYPE_INT_RGB), "png", imageFile);

        assertThatThrownBy(() -> upload.validateProcessedFile(
                new RemotePictureSource("https://images.example.com/small.png", 1920, 1080), imageFile))
                .isInstanceOf(ImageQualityException.class);
    }
}
