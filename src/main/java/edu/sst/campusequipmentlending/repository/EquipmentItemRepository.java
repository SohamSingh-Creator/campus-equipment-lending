package edu.sst.campusequipmentlending.repository;

import edu.sst.campusequipmentlending.entity.EquipmentItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EquipmentItemRepository extends JpaRepository<EquipmentItem, Long> {

    @Query("SELECT DISTINCT e FROM EquipmentItem e JOIN e.tags t WHERE LOWER(t) = LOWER(:tag)")
    List<EquipmentItem> findDistinctByTag(@Param("tag") String tag);

    List<EquipmentItem> findByOwner_Id(Long ownerId);
}
