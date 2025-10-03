package com.example.demo.controller;

import com.example.demo.model.Draft;
import com.example.demo.service.DraftService;
import com.example.demo.service.LockService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/drafts")
@CrossOrigin(origins = "*")
public class DraftController {

    private final DraftService draftService;
    private LockService lockService;

    public DraftController(DraftService draftService) {
        this.draftService = draftService;
    }

    /**
     * 创建草稿
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> createDraft(@RequestBody Draft draft) {
        try {
            Draft created = draftService.createDraft(draft);
            return ResponseEntity.ok(success("草稿创建成功", created));
        } catch (Exception e) {
            log.error("创建草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 获取所有草稿
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getAllDrafts() {
        try {
            List<Draft> drafts = draftService.getAllDrafts();
            return ResponseEntity.ok(success("获取成功", drafts));
        } catch (Exception e) {
            log.error("获取草稿列表失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 获取用户草稿列表
     */
    @GetMapping("/user/{userId}")
    public ResponseEntity<Map<String, Object>> getUserDrafts(@PathVariable String userId) {
        try {
            List<Draft> drafts = draftService.getUserDrafts(userId);
            return ResponseEntity.ok(success("获取成功", drafts));
        } catch (Exception e) {
            log.error("获取用户草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 锁定草稿(开始编辑)
     */
    @PostMapping("/{draftId}/lock")
    public ResponseEntity<Map<String, Object>> lockDraft(
            @PathVariable String draftId,
            @RequestParam String userId) {
        try {
            Draft draft = draftService.getDraftWithLock(draftId, userId);
            return ResponseEntity.ok(success("草稿已锁定", draft));
        } catch (Exception e) {
            log.error("锁定草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 更新草稿(支持自动保存)
     */
    @PutMapping("/{draftId}")
    public ResponseEntity<Map<String, Object>> updateDraft(
            @PathVariable String draftId,
            @RequestParam String userId,
            @RequestBody Map<String, String> updates) {
        try {
            String title = updates.get("title");
            String content = updates.get("content");
            Draft updated = draftService.updateDraft(draftId, userId, title, content);
            return ResponseEntity.ok(success("草稿更新成功", updated));
        } catch (Exception e) {
            log.error("更新草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 发布草稿(加锁防止重复提交)
     */
    @PostMapping("/{draftId}/publish")
    public ResponseEntity<Map<String, Object>> publishDraft(
            @PathVariable String draftId,
            @RequestParam String userId) {
        try {
            Draft published = draftService.publishDraft(draftId, userId);
            return ResponseEntity.ok(success("草稿已发布", published));
        } catch (Exception e) {
            log.error("发布草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 获取用户最新未发布草稿
     */
    @GetMapping("/user/{userId}/latest-unpublished")
    public ResponseEntity<Map<String, Object>> getLatestUnpublishedDraft(@PathVariable String userId) {
        try {
            Draft draft = draftService.getLatestUnpublishedDraft(userId);
            return ResponseEntity.ok(success("获取成功", draft));
        } catch (Exception e) {
            log.error("获取最新草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 释放草稿锁
     */
    @PostMapping("/{draftId}/unlock")
    public ResponseEntity<Map<String, Object>> unlockDraft(
            @PathVariable String draftId,
            @RequestParam String userId) {
        try {
            draftService.releaseDraft(draftId, userId);
            return ResponseEntity.ok(success("草稿已解锁", null));
        } catch (Exception e) {
            log.error("释放草稿锁失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 删除草稿
     */
    @DeleteMapping("/{draftId}")
    public ResponseEntity<Map<String, Object>> deleteDraft(
            @PathVariable String draftId,
            @RequestParam String userId) {
        try {
            draftService.deleteDraft(draftId, userId);
            return ResponseEntity.ok(success("草稿已删除", null));
        } catch (Exception e) {
            log.error("删除草稿失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    /**
     * 检查草稿锁状态
     */
    @GetMapping("/{draftId}/lock-status")
    public ResponseEntity<Map<String, Object>> checkLockStatus(@PathVariable String draftId) {
        try {
            boolean locked = lockService.isLocked(draftId);
            Map<String, Object> data = new HashMap<>();
            data.put("locked", locked);
            return ResponseEntity.ok(success("获取锁状态成功", data));
        } catch (Exception e) {
            log.error("检查锁状态失败", e);
            return ResponseEntity.badRequest().body(error(e.getMessage()));
        }
    }

    private Map<String, Object> success(String message, Object data) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("message", message);
        result.put("data", data);
        return result;
    }

    private Map<String, Object> error(String message) {
        Map<String, Object> result = new HashMap<>();
        result.put("success", false);
        result.put("message", message);
        return result;
    }

    /**
     * 检查草稿是否被锁定
     */
    public boolean isDraftLocked(String draftId) {
        return lockService.isLocked(draftId);
    }
}