package com.telus.visyn.model.vo;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class PictureVOContractTest {

    @Test
    void publicPictureVoDoesNotExposeSourceUrl() {
        assertThat(Arrays.stream(PictureVO.class.getDeclaredFields()).map(java.lang.reflect.Field::getName))
                .doesNotContain("sourceUrl", "sourceUrlHash");
    }
}
