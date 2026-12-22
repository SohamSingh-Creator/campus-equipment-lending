package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.dto.NotificationResponse;
import edu.sst.campusequipmentlending.entity.LoanRequest;
import edu.sst.campusequipmentlending.entity.Notification;
import edu.sst.campusequipmentlending.entity.NotificationType;
import edu.sst.campusequipmentlending.entity.UserAccount;
import edu.sst.campusequipmentlending.exception.ResourceNotFoundException;
import edu.sst.campusequipmentlending.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void createLoanNotification(
            UserAccount recipient,
            LoanRequest loan,
            NotificationType type,
            String title,
            String message
    ) {
        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setLoanRequest(loan);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> findForUser(Long userId) {
        return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public NotificationResponse markAsRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with id: " + notificationId));
        notification.setRead(true);
        return toResponse(notificationRepository.save(notification));
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getLoanRequest() != null ? notification.getLoanRequest().getId() : null,
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
