package com.example.demo.service;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class LockService {

    private static final String LOCK_PREFIX = "lock:draft:";
    
    private final RedissonClient redissonClient;

    @Value("${draft.lock.wait-time:5}")
    private long waitTime;

    @Value("${draft.lock.lease-time:30}")
    private long leaseTime;

    public LockService(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    /**
     * 尝试获取锁
     */
    public boolean tryLock(String draftId, String userId) {
        String lockKey = LOCK_PREFIX + draftId;
        RLock lock = redissonClient.getLock(lockKey);
        
        try {
            boolean acquired = lock.tryLock(waitTime, leaseTime, TimeUnit.SECONDS);
            if (acquired) {
                log.info("用户 {} 成功获取草稿 {} 的锁", userId, draftId);
            } else {
                log.warn("用户 {} 获取草稿 {} 的锁失败", userId, draftId);
            }
            return acquired;
        } catch (InterruptedException e) {
            log.error("获取锁时发生中断异常", e);
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 释放锁
     */
    public void unlock(String draftId, String userId) {
        String lockKey = LOCK_PREFIX + draftId;
        RLock lock = redissonClient.getLock(lockKey);
        
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
            log.info("用户 {} 释放草稿 {} 的锁", userId, draftId);
        } else {
            log.warn("用户 {} 尝试释放不属于自己的锁: {}", userId, draftId);
        }
    }

    /**
     * 检查锁是否被持有
     */
    public boolean isLocked(String draftId) {
        String lockKey = LOCK_PREFIX + draftId;
        RLock lock = redissonClient.getLock(lockKey);
        return lock.isLocked();
    }

    /**
     * 强制释放锁(管理员操作)
     */
    public void forceUnlock(String draftId) {
        String lockKey = LOCK_PREFIX + draftId;
        RLock lock = redissonClient.getLock(lockKey);
        
        if (lock.isLocked()) {
            lock.forceUnlock();
            log.info("强制释放草稿 {} 的锁", draftId);
        }
    }
}