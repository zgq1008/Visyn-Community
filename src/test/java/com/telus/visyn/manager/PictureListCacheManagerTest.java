package com.telus.visyn.manager;

import com.telus.visyn.model.dto.picture.PictureQueryRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PictureListCacheManagerTest {

    private PictureListCacheManager cacheManager;
    private ValueOperations<String, String> valueOperations;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        cacheManager = new PictureListCacheManager();
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        ReflectionTestUtils.setField(cacheManager, "stringRedisTemplate", redisTemplate);
    }

    @Test
    void invalidationSwitchesCacheVersionAndClearsLocalCache() {
        PictureQueryRequest request = new PictureQueryRequest();
        request.setSearchText("风景");
        when(valueOperations.get(PictureListCacheManager.CACHE_VERSION_KEY))
                .thenReturn("7", "8");

        String oldKey = cacheManager.buildCacheKey(request);
        cacheManager.putLocal(oldKey, "old-value");
        when(valueOperations.increment(PictureListCacheManager.CACHE_VERSION_KEY)).thenReturn(8L);

        assertThat(cacheManager.invalidateAll()).isTrue();
        String newKey = cacheManager.buildCacheKey(request);

        assertThat(oldKey).contains(":7:");
        assertThat(newKey).contains(":8:").isNotEqualTo(oldKey);
        assertThat(cacheManager.getLocal(oldKey)).isNull();
        verify(valueOperations).increment(PictureListCacheManager.CACHE_VERSION_KEY);
    }

    @Test
    void redisFailureStillClearsLocalCache() {
        cacheManager.putLocal("local-key", "old-value");
        when(valueOperations.increment(PictureListCacheManager.CACHE_VERSION_KEY))
                .thenThrow(new IllegalStateException("redis unavailable"));

        assertThat(cacheManager.invalidateAll()).isFalse();
        assertThat(cacheManager.getLocal("local-key")).isNull();
    }
}
