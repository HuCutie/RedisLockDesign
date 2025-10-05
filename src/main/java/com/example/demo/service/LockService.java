package com.example.demo.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LockService {
    
    private static final String LOCK_PREFIX = "lock:draft:";
    private static final String HOLDER_PREFIX = "holder:draft:";
    private static final long DEFAULT_EXPIRE_TIME = 30;
    
    private final RedisTemplate<String, Object> redisTemplate;
    
    // Lua脚本: 原子性释放锁
    private static final String UNLOCK_SCRIPT = 
        "if redis.call('get', KEYS[1]) == ARGV[1] then " +
        "    redis.call('del', KEYS[1]) " +
        "    redis.call('del', KEYS[2]) " +
        "    return 1 " +
        "else " +
        "    return 0 " +
        "end";
    
    // Lua脚本: 原子性续期
    private static final String RENEW_SCRIPT = 
        "if redis.call('get', KEYS[1]) == ARGV[1] then " +
        "    redis.call('expire', KEYS[1], ARGV[2]) " +
        "    redis.call('expire', KEYS[2], ARGV[2]) " +
        "    return 1 " +
        "else " +
        "    return 0 " +
        "end";
    
    public LockService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }
    
    public String tryLock(String draftId, String userId) {
        String lockKey = LOCK_PREFIX + draftId;
        String holderKey = HOLDER_PREFIX + draftId;
        String lockToken = UUID.randomUUID().toString();
        
        Boolean success = redisTemplate.opsForValue()
            .setIfAbsent(lockKey, lockToken, DEFAULT_EXPIRE_TIME, TimeUnit.SECONDS);
        
        if (Boolean.TRUE.equals(success)) {
            redisTemplate.opsForValue()
                .set(holderKey, userId, DEFAULT_EXPIRE_TIME, TimeUnit.SECONDS);
            log.info("用户 {} 成功获取草稿 {} 的锁, token={}", userId, draftId, lockToken);
            return lockToken;
        }
        
        log.warn("用户 {} 获取草稿 {} 的锁失败", userId, draftId);
        return null;
    }
    
    public boolean unlock(String draftId, String lockToken) {
        String lockKey = LOCK_PREFIX + draftId;
        String holderKey = HOLDER_PREFIX + draftId;
        
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(UNLOCK_SCRIPT);
        script.setResultType(Long.class);
        
        Long result = redisTemplate.execute(
            script,
            Arrays.asList(lockKey, holderKey),
            lockToken
        );
        
        boolean success = Long.valueOf(1).equals(result);
        if (success) {
            log.info("成功释放锁: draftId={}", draftId);
        } else {
            log.warn("释放锁失败: draftId={}", draftId);
        }
        return success;
    }
    
    public boolean renewLock(String draftId, String lockToken) {
        String lockKey = LOCK_PREFIX + draftId;
        String holderKey = HOLDER_PREFIX + draftId;
        
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(RENEW_SCRIPT);
        script.setResultType(Long.class);
        
        Long result = redisTemplate.execute(
            script,
            Arrays.asList(lockKey, holderKey),
            lockToken,
            String.valueOf(DEFAULT_EXPIRE_TIME)
        );
        
        boolean success = Long.valueOf(1).equals(result);
        if (success) {
            log.debug("成功续期锁: draftId={}", draftId);
        } else {
            log.warn("续期失败: draftId={}", draftId);
        }
        return success;
    }
    
    public boolean isLocked(String draftId) {
        String lockKey = LOCK_PREFIX + draftId;
        return Boolean.TRUE.equals(redisTemplate.hasKey(lockKey));
    }
    
    public String getLockHolder(String draftId) {
        String holderKey = HOLDER_PREFIX + draftId;
        Object holder = redisTemplate.opsForValue().get(holderKey);
        return holder != null ? holder.toString() : null;
    }
    
    public void forceUnlock(String draftId) {
        String lockKey = LOCK_PREFIX + draftId;
        String holderKey = HOLDER_PREFIX + draftId;
        redisTemplate.delete(lockKey);
        redisTemplate.delete(holderKey);
        log.warn("强制释放锁: draftId={}", draftId);
    }
}