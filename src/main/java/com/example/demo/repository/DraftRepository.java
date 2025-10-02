package com.example.demo.repository;

import com.example.demo.model.Draft;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Repository
public class DraftRepository {

    private static final String DRAFT_KEY_PREFIX = "draft:";
    private static final String DRAFT_LIST_KEY = "draft:list";
    private final RedisTemplate<String, Object> redisTemplate;

    public DraftRepository(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public Draft save(Draft draft) {
        if (draft.getId() == null) {
            draft.setId(UUID.randomUUID().toString());
            draft.setCreateTime(LocalDateTime.now());
        }
        draft.setUpdateTime(LocalDateTime.now());
        
        String key = DRAFT_KEY_PREFIX + draft.getId();
        redisTemplate.opsForValue().set(key, draft, 24, TimeUnit.HOURS);
        redisTemplate.opsForSet().add(DRAFT_LIST_KEY, draft.getId());
        
        return draft;
    }

    public Draft findById(String id) {
        String key = DRAFT_KEY_PREFIX + id;
        return (Draft) redisTemplate.opsForValue().get(key);
    }

    public List<Draft> findAll() {
        Set<Object> ids = redisTemplate.opsForSet().members(DRAFT_LIST_KEY);
        List<Draft> drafts = new ArrayList<>();
        
        if (ids != null) {
            for (Object id : ids) {
                Draft draft = findById(id.toString());
                if (draft != null) {
                    drafts.add(draft);
                }
            }
        }
        
        return drafts;
    }

    public List<Draft> findByUserId(String userId) {
        List<Draft> allDrafts = findAll();
        return allDrafts.stream()
                .filter(draft -> draft.getUserId().equals(userId))
                .toList();
    }

    public void deleteById(String id) {
        String key = DRAFT_KEY_PREFIX + id;
        redisTemplate.delete(key);
        redisTemplate.opsForSet().remove(DRAFT_LIST_KEY, id);
    }
}