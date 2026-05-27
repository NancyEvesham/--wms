package com.medical.inventory.service;

import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.entity.StockRecord;
import com.medical.inventory.entity.StockRecord.StockType;
import com.medical.inventory.repository.MedicalItemRepository;
import com.medical.inventory.repository.StockRecordRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class StockRecordService {

    private final StockRecordRepository recordRepository;
    private final MedicalItemRepository itemRepository;

    public StockRecordService(StockRecordRepository recordRepository,
                              MedicalItemRepository itemRepository) {
        this.recordRepository = recordRepository;
        this.itemRepository = itemRepository;
    }

    public List<StockRecord> findAll() {
        return recordRepository.findAllByOrderByRecordTimeDesc();
    }

    public List<StockRecord> search(Long itemId, StockType type, String batchNo,
                                    LocalDate expStart, LocalDate expEnd) {
        return recordRepository.search(itemId, type, batchNo, expStart, expEnd);
    }

    public List<StockRecord> findRecent() {
        return recordRepository.findTop10ByOrderByRecordTimeDesc();
    }

    public List<StockRecord> findExpiring(int days) {
        LocalDate today = LocalDate.now();
        return recordRepository.findExpiringRecords(today, today.plusDays(days));
    }

    public StockRecord findById(Long id) {
        return recordRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("记录不存在"));
    }

    @Transactional
    public StockRecord update(Long id, Long itemId, String typeStr, long quantity,
                              String operator, String remark,
                              String batchNo, LocalDate expirationDate,
                              LocalDateTime recordTime) {
        StockRecord record = recordRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("记录不存在"));

        StockType newType;
        try {
            newType = StockType.valueOf(typeStr);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("无效的操作类型: " + typeStr);
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException("数量必须大于0");
        }

        MedicalItem newItem = itemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("物品不存在"));

        if (newType == StockType.OUT && newItem.getStock() < quantity) {
            throw new IllegalArgumentException("库存不足！当前库存：" + newItem.getStock() + "，出库数量：" + quantity);
        }

        // 1. 撤销原记录对库存的影响
        MedicalItem oldItem = record.getItem();
        StockType oldType = record.getType();
        long oldQty = record.getQuantity();
        if (oldType == StockType.IN) {
            oldItem.setStock(oldItem.getStock() - oldQty);
        } else {
            oldItem.setStock(oldItem.getStock() + oldQty);
        }
        if (oldItem != newItem) {
            itemRepository.save(oldItem);
        }

        // 2. 应用新值对库存的影响
        if (newType == StockType.IN) {
            newItem.setStock(newItem.getStock() + quantity);
        } else {
            newItem.setStock(newItem.getStock() - quantity);
        }
        itemRepository.save(newItem);

        // 3. 更新记录字段
        record.setItem(newItem);
        record.setType(newType);
        record.setQuantity(quantity);
        record.setOperator(operator);
        record.setRemark(remark);
        record.setBatchNo(batchNo != null ? batchNo.trim() : null);
        record.setExpirationDate(expirationDate);
        record.setRecordTime(recordTime);

        return recordRepository.save(record);
    }

    @Transactional
    public void softDelete(Long id) {
        StockRecord record = recordRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("记录不存在"));
        record.setDeleted(true);
        record.setDeletedAt(LocalDateTime.now());
        recordRepository.save(record);
    }

    @Transactional
    public int batchSoftDelete(List<Long> ids) {
        List<StockRecord> records = recordRepository.findAllById(ids);
        int count = 0;
        for (StockRecord r : records) {
            if (!r.getDeleted()) {
                r.setDeleted(true);
                r.setDeletedAt(LocalDateTime.now());
                recordRepository.save(r);
                count++;
            }
        }
        return count;
    }

    @Transactional
    public int cleanupExpiredDeleted() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(30);
        List<StockRecord> expired = recordRepository.findByDeletedTrueAndDeletedAtBefore(threshold);
        int count = expired.size();
        if (count > 0) {
            recordRepository.deleteAll(expired);
        }
        return count;
    }

    @Scheduled(cron = "0 3 3 * * *")
    public void scheduledCleanup() {
        int deleted = cleanupExpiredDeleted();
        if (deleted > 0) {
            System.out.println("[定时清理] 已永久删除 " + deleted + " 条过期软删除记录");
        }
    }

    public List<Map<String, Object>> getMonthlyStats() {
        List<Object[]> rows = recordRepository.findMonthlyStats();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> map = new LinkedHashMap<>();
            int yr = ((Number) row[0]).intValue();
            int mt = ((Number) row[1]).intValue();
            map.put("month", yr + "-" + String.format("%02d", mt));
            map.put("inboundQty", row[2] != null ? ((Number) row[2]).longValue() : 0L);
            map.put("outboundQty", row[3] != null ? ((Number) row[3]).longValue() : 0L);
            map.put("inboundCount", row[4] != null ? ((Number) row[4]).longValue() : 0L);
            map.put("outboundCount", row[5] != null ? ((Number) row[5]).longValue() : 0L);
            result.add(map);
        }
        return result;
    }

    public Map<Long, List<String>> getBatchNosByItem() {
        List<Object[]> rows = recordRepository.findDistinctBatchNos();
        Map<Long, List<String>> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            Long itemId = (Long) row[0];
            String batchNo = (String) row[1];
            result.computeIfAbsent(itemId, k -> new ArrayList<>()).add(batchNo);
        }
        return result;
    }

    public List<Map<String, Object>> getMonthlyOutboundByItem(int yr, int mt) {
        List<Object[]> rows = recordRepository.findMonthlyOutboundByItem(yr, mt);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", row[0]);
            map.put("qty", row[1] != null ? ((Number) row[1]).longValue() : 0L);
            result.add(map);
        }
        return result;
    }

    public List<Map<String, Object>> getMonthlyInboundByItem(int yr, int mt) {
        List<Object[]> rows = recordRepository.findMonthlyInboundByItem(yr, mt);
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : rows) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", row[0]);
            map.put("qty", row[1] != null ? ((Number) row[1]).longValue() : 0L);
            result.add(map);
        }
        return result;
    }

    @Transactional
    public StockRecord processStock(Long itemId, StockType type, long quantity,
                                     String operator, String remark,
                                     String batchNo, LocalDate expirationDate) {
        MedicalItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("物品不存在"));

        if (quantity <= 0) {
            throw new IllegalArgumentException("数量必须大于0");
        }

        if (batchNo == null || batchNo.isBlank()) {
            throw new IllegalArgumentException("批号为必填项，请输入批号");
        }

        if (type == StockType.IN) {
            if (expirationDate == null) {
                throw new IllegalArgumentException("入库时有效期为必填项");
            }
            if (expirationDate.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException("有效期不能早于当前日期，请核实。有效期：" + expirationDate);
            }
        }

        if (type == StockType.OUT) {
            if (item.getStock() < quantity) {
                throw new IllegalArgumentException("库存不足！当前库存：" + item.getStock() + "，出库数量：" + quantity);
            }
            if (!recordRepository.existsByItemIdAndBatchNo(itemId, batchNo)) {
                throw new IllegalArgumentException("批号 '" + batchNo + "' 未在入库记录中找到，请核实批号是否正确。该物品的入库批号需先在入库操作中登记。");
            }
        }

        if (type == StockType.IN) {
            item.setStock(item.getStock() + quantity);
        } else {
            item.setStock(item.getStock() - quantity);
        }
        itemRepository.save(item);

        StockRecord record = new StockRecord();
        record.setItem(item);
        record.setType(type);
        record.setQuantity(quantity);
        record.setRecordTime(LocalDateTime.now());
        record.setOperator(operator);
        record.setRemark(remark);
        record.setBatchNo(batchNo.trim());
        record.setExpirationDate(expirationDate);

        return recordRepository.save(record);
    }
}
