package com.telus.visyn.manager;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.telus.visyn.model.dto.picture.PictureQueryRequest;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 图片列表缓存管理器。
 *
 * <p>缓存键包含 Redis 中的全局版本号。图片数据发生变化时只需递增版本号，
 * 后续请求就不会再命中旧版本缓存，无需使用 KEYS/SCAN 批量删除。</p>
 */
@Component
@Slf4j
public class PictureListCacheManager {

    static final String CACHE_KEY_PREFIX = "visyn:listPictureVOByPage:";
    static final String CACHE_VERSION_KEY = "visyn:listPictureVOByPage:version";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private final Cache<String, String> localCache = Caffeine.newBuilder()
            .initialCapacity(1024)
            .maximumSize(10_000L)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .build();

    /**
     * 根据当前缓存版本和查询条件生成列表缓存键。
     */
    public String buildCacheKey(PictureQueryRequest request) {
        String version = stringRedisTemplate.opsForValue().get(CACHE_VERSION_KEY);
        if (version == null || version.isBlank()) {
            version = "0";
        }
        String queryCondition = JSONUtil.toJsonStr(request);
        String hash = DigestUtils.md5DigestAsHex(
                queryCondition.getBytes(StandardCharsets.UTF_8));
        return CACHE_KEY_PREFIX + version + ":" + hash;
    }

    public String getLocal(String cacheKey) {
        return localCache.getIfPresent(cacheKey);
    }

    public void putLocal(String cacheKey, String value) {
        localCache.put(cacheKey, value);
    }

    public String getRedis(String cacheKey) {
        return stringRedisTemplate.opsForValue().get(cacheKey);
    }

    public void putRedis(String cacheKey, String value) {
        int cacheExpireSeconds = 300 + RandomUtil.randomInt(0, 300);
        stringRedisTemplate.opsForValue().set(
                cacheKey, value, cacheExpireSeconds, TimeUnit.SECONDS);
    }

    /**
     * 使全部图片列表缓存失效。
     *
     * @return Redis 全局版本号是否递增成功；本机缓存始终会被清空
     */
    public boolean invalidateAll() {
        localCache.invalidateAll();
        try {
            stringRedisTemplate.opsForValue().increment(CACHE_VERSION_KEY);
            return true;
        } catch (RuntimeException e) {
            // 数据库写入已经完成时不能再伪装成业务回滚，保留短 TTL 兜底并记录告警。
            log.error("图片列表 Redis 缓存版本更新失败，本地缓存已清空", e);
            return false;
        }
    }
}
