package com.telus.visyn.service;

import java.util.List;

/**
 * 图片搜索服务。返回搜索结果中的原始图片地址，不返回缩略图地址。
 */
public interface PictureSearchService {
    List<String> searchOriginalUrls(String searchText, int offset, int limit);
}
