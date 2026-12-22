package edu.sst.campusequipmentlending.repository;

import edu.sst.campusequipmentlending.entity.EquipmentItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EquipmentItemRepository extends JpaRepository<EquipmentItem, Long>, JpaSpecificationExecutor<EquipmentItem> {

    @Query("SELECT DISTINCT e FROM EquipmentItem e JOIN e.tags t WHERE LOWER(t) = LOWER(:tag)")
    List<EquipmentItem> findDistinctByTag(@Param("tag") String tag);

    List<EquipmentItem> findByOwner_Id(Long ownerId);

    Optional<EquipmentItem> findByAssetTagIgnoreCase(String assetTag);

    boolean existsByAssetTagIgnoreCase(String assetTag);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EquipmentItem e WHERE e.id = :id")
    Optional<EquipmentItem> findByIdForUpdate(@Param("id") Long id);
}
