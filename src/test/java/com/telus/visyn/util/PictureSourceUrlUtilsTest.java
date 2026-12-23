package com.telus.visyn.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PictureSourceUrlUtilsTest {

    @Test
    void preservesEncodedOssSignature() {
        String signedUrl = "https://dashscope-result-bj.oss-cn-beijing.aliyuncs.com/a%2Fb.png"
                + "?Expires=123&OSSAccessKeyId=test&Signature=abc%2Bdef%2Fghi%3D";

        String normalized = PictureSourceUrlUtils.normalize(signedUrl);

        assertThat(normalized).isEqualTo(signedUrl);
        assertThat(normalized).doesNotContain("%252B", "%252F", "%253D");
    }

    @Test
    void removesFragmentWithoutChangingSignedQuery() {
        String signedUrl = "https://example.com/image.png?Signature=abc%2Bdef%3D#preview";

        assertThat(PictureSourceUrlUtils.normalize(signedUrl))
                .isEqualTo("https://example.com/image.png?Signature=abc%2Bdef%3D");
    }
}
