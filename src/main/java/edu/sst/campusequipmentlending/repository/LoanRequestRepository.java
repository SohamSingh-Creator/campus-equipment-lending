package edu.sst.campusequipmentlending.repository;

import edu.sst.campusequipmentlending.entity.LoanRequest;
import edu.sst.campusequipmentlending.entity.LoanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LoanRequestRepository extends JpaRepository<LoanRequest, Long> {

    List<LoanRequest> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    List<LoanRequest> findByStudentIdAndStatusOrderByCreatedAtDesc(Long studentId, LoanStatus status);

    List<LoanRequest> findAllByOrderByCreatedAtDesc();

    List<LoanRequest> findByStatusOrderByCreatedAtDesc(LoanStatus status);

    @Query("SELECT l.item.id FROM LoanRequest l WHERE l.id = :id")
    Optional<Long> findItemIdByLoanId(@Param("id") Long id);

    @Query("""
            SELECT COUNT(l) > 0 FROM LoanRequest l
            WHERE l.item.id = :itemId
              AND l.id <> :excludeLoanId
              AND l.status IN :statuses
              AND l.startDate <= :endDate
              AND l.endDate >= :startDate
            """)
    boolean existsOverlappingLoan(
            @Param("itemId") Long itemId,
            @Param("excludeLoanId") Long excludeLoanId,
            @Param("statuses") Collection<LoanStatus> statuses,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    boolean existsByItemIdAndStatusAndIdNot(Long itemId, LoanStatus status, Long excludeId);
}
