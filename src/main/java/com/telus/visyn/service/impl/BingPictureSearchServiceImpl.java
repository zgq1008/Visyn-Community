package com.telus.visyn.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.telus.visyn.exception.BusinessException;
import com.telus.visyn.exception.ErrorCode;
import com.telus.visyn.service.PictureSearchService;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
public class BingPictureSearchServiceImpl implements PictureSearchService {

    private static final String SEARCH_ENDPOINT = "https://cn.bing.com/images/async";
    private static final int SEARCH_TIMEOUT_MILLIS = 8_000;

    @Override
    public List<String> searchOriginalUrls(String searchText, int offset, int limit) {
        String fetchUrl = SEARCH_ENDPOINT
                + "?q=" + URLEncoder.encode(searchText, StandardCharsets.UTF_8)
                + "&first=" + (offset + 1)
                + "&count=" + limit
                + "&mmasync=1";
        Document document;
        try {
            document = Jsoup.connect(fetchUrl)
                    .userAgent("Mozilla/5.0 (compatible; Visyn-Image-Importer/1.0)")
                    .timeout(SEARCH_TIMEOUT_MILLIS)
                    .get();
        } catch (IOException e) {
            log.error("图片搜索请求失败", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "图片搜索服务请求失败");
        }

        return extractOriginalUrls(document, limit);
    }

    static List<String> extractOriginalUrls(Document document, int limit) {
        Set<String> originalUrls = new LinkedHashSet<>();
        for (Element element : document.select("a.iusc")) {
            String metadata = element.attr("m");
            if (StrUtil.isBlank(metadata)) {
                metadata = element.attr("data-m");
            }
            if (StrUtil.isBlank(metadata)) {
                continue;
            }
            try {
                JSONObject object = JSONUtil.parseObj(metadata);
                String originalUrl = object.getStr("murl");
                if (StrUtil.isNotBlank(originalUrl)) {
                    originalUrls.add(originalUrl);
                }
            } catch (RuntimeException ignored) {
                // 单条搜索元数据异常不影响本页其他候选。
            }
            if (originalUrls.size() >= limit) {
                break;
            }
        }
        return new ArrayList<>(originalUrls);
    }
}
