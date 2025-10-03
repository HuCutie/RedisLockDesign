package com.example.demo.service;

import com.example.demo.model.Draft;
import com.example.demo.repository.DraftRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class DraftService {

    private final DraftRepository draftRepository;
    private final LockService lockService;

    public DraftService(DraftRepository draftRepository, LockService lockService) {
        this.draftRepository = draftRepository;
        this.lockService = lockService;
    }

    /**
     * 创建草稿
     */
    public Draft createDraft(Draft draft) {
        log.info("创建草稿: userId={}, title={}", draft.getUserId(), draft.getTitle());
        return draftRepository.save(draft);
    }

    /**
     * 获取草稿(尝试加锁)
     */
    public Draft getDraftWithLock(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        boolean locked = lockService.tryLock(draftId, userId);
        if (locked) {
            draft.setLockedBy(userId);
            draft.setLockTime(LocalDateTime.now());
            draftRepository.save(draft);
        } else {
            Draft lockedDraft = draftRepository.findById(draftId);
            throw new RuntimeException("草稿正在被用户 " + lockedDraft.getLockedBy() + " 编辑");
        }

        return draft;
    }

    /**
     * 更新草稿(支持自动保存,无需锁定)
     */
    public Draft updateDraft(String draftId, String userId, String title, String content) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        // 只有草稿作者才能更新
        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限编辑此草稿");
        }

        // 如果草稿已被锁定(已发布),不允许自动保存更新
        if (draft.getLockedBy() != null && !userId.equals(draft.getLockedBy())) {
            throw new RuntimeException("草稿已被其他用户锁定");
        }

        draft.setTitle(title);
        draft.setContent(content);
        draft.setUpdateTime(LocalDateTime.now());

        log.info("更新草稿: id={}, userId={}", draftId, userId);
        return draftRepository.save(draft);
    }

    /**
     * 发布草稿(加锁保证幂等性)
     */
    public Draft publishDraft(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限发布此草稿");
        }

        // 如果已经被锁定,说明已发布
        if (draft.getLockedBy() != null) {
            throw new RuntimeException("草稿已被发布,请勿重复提交");
        }

        // 尝试加锁(防止重复提交)
        boolean locked = lockService.tryLock(draftId, userId);
        if (!locked) {
            throw new RuntimeException("草稿正在被处理中,请稍后再试");
        }

        try {
            draft.setLockedBy(userId);
            draft.setLockTime(LocalDateTime.now());
            draftRepository.save(draft);
            
            log.info("发布草稿: id={}, userId={}", draftId, userId);
            return draft;
        } catch (Exception e) {
            // 发布失败,释放锁
            lockService.unlock(draftId, userId);
            throw e;
        }
    }

    /**
     * 获取用户最新的未发布草稿
     */
    public Draft getLatestUnpublishedDraft(String userId) {
        List<Draft> userDrafts = draftRepository.findByUserId(userId);
        return userDrafts.stream()
                .filter(draft -> draft.getLockedBy() == null)
                .max((d1, d2) -> d1.getUpdateTime().compareTo(d2.getUpdateTime()))
                .orElse(null);
    }

    /**
     * 释放草稿锁
     */
    public void releaseDraft(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft != null) {
            draft.setLockedBy(null);
            draft.setLockTime(null);
            draftRepository.save(draft);
        }

        lockService.unlock(draftId, userId);
        log.info("释放草稿锁: id={}, userId={}", draftId, userId);
    }

    /**
     * 获取用户的草稿列表
     */
    public List<Draft> getUserDrafts(String userId) {
        return draftRepository.findByUserId(userId);
    }

    /**
     * 获取所有草稿
     */
    public List<Draft> getAllDrafts() {
        return draftRepository.findAll();
    }

    /**
     * 删除草稿
     */
    public void deleteDraft(String draftId, String userId) {
        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getUserId())) {
            throw new RuntimeException("您没有权限删除此草稿");
        }

        // 强制释放锁
        lockService.forceUnlock(draftId);
        draftRepository.deleteById(draftId);
        log.info("删除草稿: id={}, userId={}", draftId, userId);
    }
}