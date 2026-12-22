package edu.sst.campusequipmentlending.service;

import edu.sst.campusequipmentlending.dto.LoanDecisionRequest;
import edu.sst.campusequipmentlending.dto.LoanRequestCreateRequest;
import edu.sst.campusequipmentlending.dto.LoanRequestResponse;
import edu.sst.campusequipmentlending.entity.EquipmentItem;
import edu.sst.campusequipmentlending.entity.LoanRequest;
import edu.sst.campusequipmentlending.entity.LoanStatus;
import edu.sst.campusequipmentlending.entity.NotificationType;
import edu.sst.campusequipmentlending.entity.UserAccount;
import edu.sst.campusequipmentlending.exception.BadRequestException;
import edu.sst.campusequipmentlending.exception.ConflictException;
import edu.sst.campusequipmentlending.exception.ForbiddenException;
import edu.sst.campusequipmentlending.exception.ResourceNotFoundException;
import edu.sst.campusequipmentlending.repository.EquipmentItemRepository;
import edu.sst.campusequipmentlending.repository.LoanRequestRepository;
import edu.sst.campusequipmentlending.repository.UserAccountRepository;
import edu.sst.campusequipmentlending.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;

@Service
public class LoanRequestService {

    private static final Set<LoanStatus> RESERVING_STATUSES = Set.of(LoanStatus.APPROVED, LoanStatus.CHECKED_OUT);

    private final LoanRequestRepository loanRequestRepository;
    private final EquipmentItemRepository equipmentItemRepository;
    private final UserAccountRepository userAccountRepository;
    private final NotificationService notificationService;

    public LoanRequestService(
            LoanRequestRepository loanRequestRepository,
            EquipmentItemRepository equipmentItemRepository,
            UserAccountRepository userAccountRepository,
            NotificationService notificationService
    ) {
        this.loanRequestRepository = loanRequestRepository;
        this.equipmentItemRepository = equipmentItemRepository;
        this.userAccountRepository = userAccountRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public LoanRequestResponse create(LoanRequestCreateRequest request, AuthenticatedUser currentUser) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new BadRequestException("endDate must not be before startDate");
        }

        EquipmentItem item = equipmentItemRepository.findById(request.itemId())
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentItem not found with id: " + request.itemId()));

        if (item.isRetired()) {
            throw new ConflictException("Retired equipment cannot accept new loan requests: " + item.getAssetName());
        }

        UserAccount student = getUserOrThrow(currentUser.getId());

        LoanRequest loan = new LoanRequest();
        loan.setStudent(student);
        loan.setItem(item);
        loan.setStartDate(request.startDate());
        loan.setEndDate(request.endDate());
        loan.setStatus(LoanStatus.PENDING);
        loan.setPurpose(trimOrNull(request.purpose()));

        return toResponse(loanRequestRepository.save(loan));
    }

    @Transactional(readOnly = true)
    public List<LoanRequestResponse> findAllForUser(AuthenticatedUser currentUser, LoanStatus status) {
        List<LoanRequest> loans;
        if (currentUser.isStaff()) {
            loans = status != null
                    ? loanRequestRepository.findByStatusOrderByCreatedAtDesc(status)
                    : loanRequestRepository.findAllByOrderByCreatedAtDesc();
        } else {
            loans = status != null
                    ? loanRequestRepository.findByStudentIdAndStatusOrderByCreatedAtDesc(currentUser.getId(), status)
                    : loanRequestRepository.findByStudentIdOrderByCreatedAtDesc(currentUser.getId());
        }
        return loans.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public LoanRequestResponse findById(Long id, AuthenticatedUser currentUser) {
        LoanRequest loan = getLoanOrThrow(id);
        if (!currentUser.isStaff() && !loan.getStudent().getId().equals(currentUser.getId())) {
            throw new ForbiddenException("You do not have permission to view this loan request");
        }
        return toResponse(loan);
    }

    /**
     * Atomically approves a pending loan request by acquiring a PESSIMISTIC_WRITE row lock
     * on the parent EquipmentItem before checking overlapping APPROVED/CHECKED_OUT loans.
     * This prevents concurrent approvals from double-booking the same physical unit.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanRequestResponse approve(Long loanId, AuthenticatedUser staffUser, LoanDecisionRequest decision) {
        Long itemId = loanRequestRepository.findItemIdByLoanId(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("LoanRequest not found with id: " + loanId));

        EquipmentItem lockedItem = equipmentItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentItem not found with id: " + itemId));

        LoanRequest loan = getLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new ConflictException("Only PENDING loan requests can be approved. Current status: " + loan.getStatus());
        }
        if (lockedItem.isRetired()) {
            throw new ConflictException("Cannot approve a loan for retired equipment: " + lockedItem.getAssetName());
        }

        boolean hasOverlap = loanRequestRepository.existsOverlappingLoan(
                lockedItem.getId(),
                loan.getId(),
                RESERVING_STATUSES,
                loan.getStartDate(),
                loan.getEndDate()
        );
        if (hasOverlap) {
            throw new ConflictException(
                    "Equipment '" + lockedItem.getAssetName()
                            + "' already has an overlapping approved or checked-out loan between "
                            + loan.getStartDate() + " and " + loan.getEndDate()
            );
        }

        UserAccount staff = getUserOrThrow(staffUser.getId());
        loan.setStatus(LoanStatus.APPROVED);
        loan.setDecidedBy(staff);
        loan.setDecidedAt(Instant.now());
        if (decision != null && decision.note() != null) {
            loan.setStaffNote(decision.note().trim());
        }
        LoanRequest saved = loanRequestRepository.save(loan);

        notificationService.createLoanNotification(
                saved.getStudent(),
                saved,
                NotificationType.LOAN_APPROVED,
                "Loan Request Approved",
                "Your request for " + lockedItem.getAssetName()
                        + " (" + saved.getStartDate() + " to " + saved.getEndDate() + ") has been approved."
        );

        return toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanRequestResponse decline(Long loanId, AuthenticatedUser staffUser, LoanDecisionRequest decision) {
        LoanRequest loan = getLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new ConflictException("Only PENDING loan requests can be declined. Current status: " + loan.getStatus());
        }

        UserAccount staff = getUserOrThrow(staffUser.getId());
        loan.setStatus(LoanStatus.DECLINED);
        loan.setDecidedBy(staff);
        loan.setDecidedAt(Instant.now());
        if (decision != null && decision.note() != null) {
            loan.setStaffNote(decision.note().trim());
        }
        LoanRequest saved = loanRequestRepository.save(loan);

        String noteSuffix = (saved.getStaffNote() != null && !saved.getStaffNote().isBlank())
                ? " Note: " + saved.getStaffNote()
                : "";
        notificationService.createLoanNotification(
                saved.getStudent(),
                saved,
                NotificationType.LOAN_DECLINED,
                "Loan Request Declined",
                "Your request for " + saved.getItem().getAssetName()
                        + " (" + saved.getStartDate() + " to " + saved.getEndDate() + ") has been declined." + noteSuffix
        );

        return toResponse(saved);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanRequestResponse cancel(Long loanId, AuthenticatedUser currentUser) {
        LoanRequest loan = getLoanOrThrow(loanId);
        if (!loan.getStudent().getId().equals(currentUser.getId())) {
            throw new ForbiddenException("Students can only cancel their own loan requests");
        }
        if (loan.getStatus() != LoanStatus.PENDING && loan.getStatus() != LoanStatus.APPROVED) {
            throw new ConflictException("Only PENDING or APPROVED loan requests can be cancelled. Current status: " + loan.getStatus());
        }

        loan.setStatus(LoanStatus.CANCELLED);
        return toResponse(loanRequestRepository.save(loan));
    }

    /**
     * Records physical pickup after acquiring a PESSIMISTIC_WRITE lock on the parent EquipmentItem
     * and verifying the item has physically been returned from any previous loan.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanRequestResponse recordPickup(Long loanId, AuthenticatedUser staffUser, LoanDecisionRequest decision) {
        Long itemId = loanRequestRepository.findItemIdByLoanId(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("LoanRequest not found with id: " + loanId));

        EquipmentItem lockedItem = equipmentItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentItem not found with id: " + itemId));

        LoanRequest loan = getLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.APPROVED) {
            throw new ConflictException("Only APPROVED loan requests can be picked up. Current status: " + loan.getStatus());
        }

        boolean stillCheckedOut = loanRequestRepository.existsByItemIdAndStatusAndIdNot(
                lockedItem.getId(),
                LoanStatus.CHECKED_OUT,
                loan.getId()
        );
        if (stillCheckedOut) {
            throw new ConflictException(
                    "Equipment '" + lockedItem.getAssetName()
                            + "' has not been physically returned from a previous loan yet"
            );
        }

        loan.setStatus(LoanStatus.CHECKED_OUT);
        loan.setPickedUpAt(Instant.now());
        if (decision != null && decision.note() != null) {
            loan.setStaffNote(decision.note().trim());
        }
        return toResponse(loanRequestRepository.save(loan));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public LoanRequestResponse recordReturn(Long loanId, AuthenticatedUser staffUser, LoanDecisionRequest decision) {
        Long itemId = loanRequestRepository.findItemIdByLoanId(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("LoanRequest not found with id: " + loanId));

        equipmentItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("EquipmentItem not found with id: " + itemId));

        LoanRequest loan = getLoanOrThrow(loanId);
        if (loan.getStatus() != LoanStatus.CHECKED_OUT) {
            throw new ConflictException("Only CHECKED_OUT loans can be returned. Current status: " + loan.getStatus());
        }

        loan.setStatus(LoanStatus.RETURNED);
        loan.setReturnedAt(Instant.now());
        if (decision != null && decision.note() != null) {
            loan.setStaffNote(decision.note().trim());
        }
        return toResponse(loanRequestRepository.save(loan));
    }

    private LoanRequest getLoanOrThrow(Long id) {
        return loanRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("LoanRequest not found with id: " + id));
    }

    private UserAccount getUserOrThrow(Long id) {
        return userAccountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private String trimOrNull(String value) {
        return value == null ? null : value.trim();
    }

    private LoanRequestResponse toResponse(LoanRequest loan) {
        return new LoanRequestResponse(
                loan.getId(),
                loan.getStudent().getId(),
                loan.getStudent().getFullName(),
                loan.getStudent().getEmail(),
                loan.getItem().getId(),
                loan.getItem().getAssetName(),
                loan.getItem().getAssetTag(),
                loan.getStartDate(),
                loan.getEndDate(),
                loan.getStatus(),
                loan.getPurpose(),
                loan.getStaffNote(),
                loan.getDecidedBy() != null ? loan.getDecidedBy().getId() : null,
                loan.getDecidedBy() != null ? loan.getDecidedBy().getFullName() : null,
                loan.getDecidedAt(),
                loan.getPickedUpAt(),
                loan.getReturnedAt(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
