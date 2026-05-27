package com.medical.inventory.repository;

import com.medical.inventory.entity.MedicalItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MedicalItemRepository extends JpaRepository<MedicalItem, Long> {

    boolean existsByItemCode(String itemCode);
    boolean existsByItemCodeAndIdNot(String itemCode, Long id);

    List<MedicalItem> findAllByOrderByUpdateTimeDesc();

    @Query("SELECT m FROM MedicalItem m WHERE " +
           "(:keyword IS NULL OR m.name LIKE %:keyword% OR m.itemCode LIKE %:keyword% OR m.brand LIKE %:keyword%) " +
           "AND (:categoryId IS NULL OR m.category.id = :categoryId) " +
           "ORDER BY m.updateTime DESC")
    List<MedicalItem> search(@Param("keyword") String keyword, @Param("categoryId") Long categoryId);

    @Query("SELECT m FROM MedicalItem m WHERE m.stock <= m.minStockThreshold ORDER BY m.stock ASC")
    List<MedicalItem> findLowStockItems();

    List<MedicalItem> findByCategoryId(Long categoryId);

    @Query("SELECT m FROM MedicalItem m WHERE m.expirationDate IS NOT NULL AND m.expirationDate >= :today AND m.expirationDate <= :deadline ORDER BY m.expirationDate ASC")
    List<MedicalItem> findExpiringItems(@Param("today") java.time.LocalDate today, @Param("deadline") java.time.LocalDate deadline);

    @Query("SELECT COALESCE(SUM(m.stock), 0) FROM MedicalItem m WHERE m.category.id = :categoryId")
    Long sumStockByCategoryId(@Param("categoryId") Long categoryId);

    long countByCategoryId(Long categoryId);
}
