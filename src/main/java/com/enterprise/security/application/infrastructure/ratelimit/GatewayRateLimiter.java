package com.enterprise.security.application.infrastructure.ratelimit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.enterprise.security.kernel.ratelimit.FailOpenMonitor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.GenericToStringSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Collections;

/**
 * GatewayRateLimiter — Sliding Window Counter via Redis Lua.
 *
 * Limits:
 *   read  → 500 req/sec per tenant (list/get routes, stats)
 *   write → 100 req/sec per tenant (create/update/delete/activate)
 *   reload → 5 req/min per tenant (reload routing table is expensive)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayRateLimiter {

    private final RedisTemplate<String, Object> redis;

    private static final String LUA =
            "local key=KEYS[1];local now=tonumber(ARGV[1]);local window=tonumber(ARGV[2]);" +
            "local limit=tonumber(ARGV[3]);local expires=tonumber(ARGV[4]);local member=ARGV[5];" +
            "redis.call('ZREMRANGEBYSCORE',key,0,now-window*1000);" +
            "local count=redis.call('ZCARD',key);" +
            "if count<limit then redis.call('ZADD',key,now,member);" +
            "redis.call('EXPIRE',key,expires);return 1 end;return 0";

    private static final DefaultRedisScript<Long> SCRIPT;

    /**
     * G11-01 (CRITICAL): the injected template JSON-serializes script ARGV, so numeric args reached
     * Redis JSON-quoted, {@code tonumber} returned nil, the Lua threw, and {@code check} swallowed it
     * (fail-open) — gateway-management read/write/reload limits silently never enforced. Pass an
     * explicit string args-serializer so ARGV are raw.
     */
    private static final RedisSerializer<String> ARGS_SERIALIZER = RedisSerializer.string();
    private static final GenericToStringSerializer<Long> RESULT_SERIALIZER =
            new GenericToStringSerializer<>(Long.class);

    static {
        SCRIPT = new DefaultRedisScript<>();
        SCRIPT.setScriptText(LUA);
        SCRIPT.setResultType(Long.class);
    }

    /** Read operations: list, get route/policy, stats */
    public void checkRead(String tenantId) {
        check("rl:gw:read:" + tenantId, 500, 1);
    }

    /** Write operations: create/update/delete/activate/attach */
    public void checkWrite(String tenantId) {
        check("rl:gw:write:" + tenantId, 100, 1);
    }

    /** Reload routing table: max 5 per minute (expensive operation) */
    public void checkReload(String tenantId) {
        check("rl:gw:reload:" + tenantId, 5, 60);
    }

    private void check(String key, int maxRequests, int windowSeconds) {
        try {
            // G9-02: عضوِ یکتای ZSET از سمتِ اپلیکیشن (نه math.random داخل Lua).
            String member = System.currentTimeMillis() + "-" + java.util.UUID.randomUUID();
            Long result = redis.execute(SCRIPT,
                    ARGS_SERIALIZER,
                    RESULT_SERIALIZER,
                    Collections.singletonList(key),
                    String.valueOf(System.currentTimeMillis()),
                    String.valueOf(windowSeconds),
                    String.valueOf(maxRequests),
                    String.valueOf(windowSeconds + 1),
                    member);
            if (result == null || result == 0L) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Gateway rate limit exceeded");
            }
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            // Fail-open: Redis down → allow request. G12-01: now counted + SECURITY_FAIL_OPEN marker.
            FailOpenMonitor.record("rate-limit.gateway-mgmt", e.getMessage());
        }
    }
}
