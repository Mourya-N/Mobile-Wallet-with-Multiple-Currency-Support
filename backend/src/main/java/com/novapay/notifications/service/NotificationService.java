package com.novapay.notifications.service;

import com.novapay.common.dto.PageResponse;
import com.novapay.common.exception.BusinessException;
import com.novapay.common.exception.ErrorCode;
import com.novapay.notifications.entity.Notification;
import com.novapay.notifications.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationService {

    public record NotificationView(
            UUID id,
            String category,
            String title,
            String message,
            boolean read,
            String referenceId,
            Instant createdAt
    ) {}

    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void notifyUser(UUID userId, String category, String title, String message, String referenceId) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setCategory(category);
        n.setTitle(title);
        n.setMessage(message);
        n.setReferenceId(referenceId);
        repository.save(n);
    }

    public PageResponse<NotificationView> list(UUID userId, int page, int size) {
        var result = repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size))
                .map(n -> new NotificationView(n.getId(), n.getCategory(), n.getTitle(), n.getMessage(), n.isRead(), n.getReferenceId(), n.getCreatedAt()));
        return PageResponse.from(result);
    }

    public long unreadCount(UUID userId) {
        return repository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(UUID userId, UUID notificationId) {
        Notification n = repository.findById(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Notification not found"));
        if (!n.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Access denied");
        }
        n.setRead(true);
        repository.save(n);
    }

    @Transactional
    public void markAllAsRead(UUID userId) {
        var page = repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 200));
        page.getContent().forEach(n -> n.setRead(true));
        repository.saveAll(page.getContent());
    }
}
