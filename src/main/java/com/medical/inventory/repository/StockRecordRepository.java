package com.medical.inventory.repository;

import com.medical.inventory.entity.StockRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface StockRecordRepository extends JpaRepository<StockRecord, Long> {

    List<StockRecord> findAllByOrderByRecordTimeDesc();

    @Query("SELECT r FROM StockRecord r JOIN r.item i WHERE " +
           "(:itemId IS NULL OR i.id = :itemId) " +
           "AND (:type IS NULL OR r.type = :type) " +
           "AND (:batchNo IS NULL OR r.batchNo LIKE %:batchNo%) " +
           "AND (:expStart IS NULL OR :expEnd IS NULL OR r.expirationDate BETWEEN :expStart AND :expEnd) " +
           "ORDER BY r.recordTime DESC")
    List<StockRecord> search(@Param("itemId") Long itemId,
                             @Param("type") StockRecord.StockType type,
                             @Param("batchNo") String batchNo,
                             @Param("expStart") LocalDate expStart,
                             @Param("expEnd") LocalDate expEnd);

    List<StockRecord> findTop10ByOrderByRecordTimeDesc();

    boolean existsByItemIdAndBatchNo(Long itemId, String batchNo);

    @Query("SELECT r FROM StockRecord r WHERE r.deleted = false AND r.type = 'IN' AND r.expirationDate IS NOT NULL AND r.expirationDate >= :today AND r.expirationDate <= :deadline ORDER BY r.expirationDate ASC")
    List<StockRecord> findExpiringRecords(@Param("today") LocalDate today, @Param("deadline") LocalDate deadline);

    @Query(value = "SELECT YEAR(r.record_time) as yr, MONTH(r.record_time) as mt, " +
           "SUM(CASE WHEN r.type = 'IN' THEN r.quantity ELSE 0 END) as inbound_qty, " +
           "SUM(CASE WHEN r.type = 'OUT' THEN r.quantity ELSE 0 END) as outbound_qty, " +
           "COUNT(CASE WHEN r.type = 'IN' THEN 1 END) as inbound_count, " +
           "COUNT(CASE WHEN r.type = 'OUT' THEN 1 END) as outbound_count " +
           "FROM stock_record r WHERE r.deleted = false " +
           "GROUP BY YEAR(r.record_time), MONTH(r.record_time) ORDER BY yr, mt", nativeQuery = true)
    List<Object[]> findMonthlyStats();

    @Query(value = "SELECT i.name, SUM(r.quantity) as qty " +
           "FROM stock_record r JOIN medical_item i ON r.item_id = i.id " +
           "WHERE r.type = 'OUT' AND r.deleted = false " +
           "AND YEAR(r.record_time) = :yr AND MONTH(r.record_time) = :mt " +
           "GROUP BY i.id, i.name ORDER BY qty DESC", nativeQuery = true)
    List<Object[]> findMonthlyOutboundByItem(@Param("yr") int yr, @Param("mt") int mt);

    @Query(value = "SELECT i.name, SUM(r.quantity) as qty " +
           "FROM stock_record r JOIN medical_item i ON r.item_id = i.id " +
           "WHERE r.type = 'IN' AND r.deleted = false " +
           "AND YEAR(r.record_time) = :yr AND MONTH(r.record_time) = :mt " +
           "GROUP BY i.id, i.name ORDER BY qty DESC", nativeQuery = true)
    List<Object[]> findMonthlyInboundByItem(@Param("yr") int yr, @Param("mt") int mt);

    List<StockRecord> findByDeletedTrueAndDeletedAtBefore(LocalDateTime threshold);

    @Query("SELECT DISTINCT r.item.id, r.batchNo FROM StockRecord r WHERE r.deleted = false AND r.batchNo IS NOT NULL AND r.batchNo != ''")
    List<Object[]> findDistinctBatchNos();
}
