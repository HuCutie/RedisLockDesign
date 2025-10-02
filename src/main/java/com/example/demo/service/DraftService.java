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
     * 更新草稿
     */
    public Draft updateDraft(String draftId, String userId, String title, String content) {
        if (!lockService.isLocked(draftId)) {
            throw new RuntimeException("请先锁定草稿再进行编辑");
        }

        Draft draft = draftRepository.findById(draftId);
        if (draft == null) {
            throw new RuntimeException("草稿不存在: " + draftId);
        }

        if (!userId.equals(draft.getLockedBy())) {
            throw new RuntimeException("您没有权限编辑此草稿");
        }

        draft.setTitle(title);
        draft.setContent(content);
        draft.setUpdateTime(LocalDateTime.now());

        log.info("更新草稿: id={}, userId={}", draftId, userId);
        return draftRepository.save(draft);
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

    /**
     * 检查草稿是否被锁定
     */
    public boolean isDraftLocked(String draftId) {
        return lockService.isLocked(draftId);
    }
}