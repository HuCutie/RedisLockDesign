package com.example.demo.service;

import com.example.demo.model.Draft;
import com.example.demo.repository.DraftRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class DraftService {

    private final DraftRepository draftRepository;
    private final LockService lockService;
    private final ConcurrentHashMap<String, String> userLockTokens = new ConcurrentHashMap<>();

    public DraftService(DraftRepository draftRepository, LockService lockService) {
        this.draftRepository = draftRepository;
        this.lockService = lockService;
    }

    public Draft createDraft(Draft draft) {
        log.info("创建草稿: userId={}, title={}", draft.getUserId(), draft.getTitle());
        return draftRepository.save(draft);
    }

    public Draft startEdit(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("无权编辑此草稿");
        }

        String currentHolder = lockService.getLockHolder(draftId);
        if (currentHolder != null && !currentHolder.equals(userId)) {
            throw new RuntimeException("草稿正在被用户 " + currentHolder + " 编辑中");
        }

        String lockToken = lockService.tryLock(draftId, userId);
        if (lockToken == null) {
            throw new RuntimeException("无法获取编辑锁,请稍后再试");
        }

        String tokenKey = userId + ":" + draftId;
        userLockTokens.put(tokenKey, lockToken);

        draft.setLockedBy(userId);
        draft.setLockTime(LocalDateTime.now());
        draftRepository.save(draft);

        log.info("用户 {} 开始编辑草稿 {}", userId, draftId);
        return draft;
    }

    public Draft updateDraft(String draftId, String userId, String title, String content) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限编辑此草稿");
        }

        String tokenKey = userId + ":" + draftId;
        String lockToken = userLockTokens.get(tokenKey);

        if (lockToken != null) {
            boolean renewed = lockService.renewLock(draftId, lockToken);
            if (!renewed) {
                userLockTokens.remove(tokenKey);
                throw new RuntimeException("锁已过期,编辑权限已失效");
            }
        }

        draft.setTitle(title);
        draft.setContent(content);
        draft.setUpdateTime(LocalDateTime.now());

        log.info("更新草稿: id={}, userId={}", draftId, userId);
        return draftRepository.save(draft);
    }

    public Draft publishDraft(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限发布此草稿");
        }

        if (draft.getLockedBy() != null) {
            throw new RuntimeException("草稿已被发布,请勿重复提交");
        }

        String tokenKey = userId + ":" + draftId;
        String lockToken = userLockTokens.get(tokenKey);

        if (lockToken == null) {
            lockToken = lockService.tryLock(draftId, userId);
            if (lockToken == null) {
                throw new RuntimeException("无法获取发布锁");
            }
            userLockTokens.put(tokenKey, lockToken);
        }

        draft.setLockedBy(userId);
        draft.setLockTime(LocalDateTime.now());
        Draft published = draftRepository.save(draft);

        lockService.unlock(draftId, lockToken);
        userLockTokens.remove(tokenKey);

        log.info("发布草稿: id={}, userId={}", draftId, userId);
        return published;
    }

    public void releaseDraft(String draftId, String userId) {
        String tokenKey = userId + ":" + draftId;
        String lockToken = userLockTokens.get(tokenKey);

        if (lockToken != null) {
            lockService.unlock(draftId, lockToken);
            userLockTokens.remove(tokenKey);

            Draft draft = draftRepository.findById(draftId);
            if (draft != null) {
                draft.setLockedBy(null);
                draft.setLockTime(null);
                draftRepository.save(draft);
            }

            log.info("释放草稿锁: id={}, userId={}", draftId, userId);
        }
    }

    public List<Draft> getUserDrafts(String userId) {
        return draftRepository.findByUserId(userId);
    }

    public List<Draft> getAllDrafts() {
        return draftRepository.findAll();
    }

    public Draft getLatestUnpublishedDraft(String userId) {
        List<Draft> userDrafts = draftRepository.findByUserId(userId);
        return userDrafts.stream()
                .filter(draft -> draft.getLockedBy() == null)
                .max((d1, d2) -> d1.getUpdateTime().compareTo(d2.getUpdateTime()))
                .orElse(null);
    }

    public void deleteDraft(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限删除此草稿");
        }

        lockService.forceUnlock(draftId);
        draftRepository.deleteById(draftId);
        log.info("删除草稿: id={}, userId={}", draftId, userId);
    }

    public boolean isDraftLocked(String draftId) {
        return lockService.isLocked(draftId);
    }
}