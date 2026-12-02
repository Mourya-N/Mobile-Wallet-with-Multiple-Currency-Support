package com.novapay.identity.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RateLimitService {

    private final boolean redisEnabled;
    private final StringRedisTemplate redisTemplate;
    private final Map<String, WindowCounter> localCounters = new ConcurrentHashMap<>();

    public RateLimitService(
            @Value("${novapay.integrations.redis.enabled:false}") boolean redisEnabled,
            @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.redisEnabled = redisEnabled;
        this.redisTemplate = redisTemplate;
    }

    public boolean isAllowed(String key, int maxRequests, Duration window) {
        if (redisEnabled && redisTemplate != null) {
            try {
                String redisKey = "novapay:rl:" + key;
                Long count = redisTemplate.opsForValue().increment(redisKey);
                if (count != null && count == 1L) {
                    redisTemplate.expire(redisKey, window);
                }
                return count == null || count <= maxRequests;
            } catch (Exception ignored) {
                // Fall back to in-memory limiter if Redis is temporarily unreachable
            }
        }

        long now = Instant.now().toEpochMilli();
        long windowMs = window.toMillis();
        WindowCounter counter = localCounters.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= windowMs) {
                return new WindowCounter(now, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });
        return counter.count.get() <= maxRequests;
    }

    private record WindowCounter(long windowStartMs, AtomicInteger count) {}
}
