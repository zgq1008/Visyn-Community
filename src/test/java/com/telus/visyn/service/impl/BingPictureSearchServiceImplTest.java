package com.telus.visyn.service.impl;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BingPictureSearchServiceImplTest {

    @Test
    void extractsOriginalUrlInsteadOfThumbnailUrl() {
        String html = "<a class='iusc' m='{&quot;murl&quot;:&quot;https://img.example.com/original.jpg&quot;,"
                + "&quot;turl&quot;:&quot;https://img.example.com/thumbnail.jpg&quot;}'></a>";

        assertThat(BingPictureSearchServiceImpl.extractOriginalUrls(Jsoup.parse(html), 10))
                .containsExactly("https://img.example.com/original.jpg");
    }
}
