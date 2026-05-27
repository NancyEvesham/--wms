package com.medical.inventory.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "stock_record")
public class StockRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "item_id", nullable = false)
    private MedicalItem item;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StockType type;

    @Column(nullable = false)
    private Long quantity;

    @Column(name = "record_time")
    private LocalDateTime recordTime;

    @Column(length = 50)
    private String operator;

    @Column(length = 500)
    private String remark;

    @Column(name = "batch_no", length = 100)
    private String batchNo;

    @Column(name = "expiration_date")
    private LocalDate expirationDate;

    @Column(nullable = false)
    private Boolean deleted = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    public enum StockType {
        IN, OUT
    }

    /**
     * 计算距离永久删除还剩多少天（30天倒计时），返回 null 表示未删除。
     */
    public Long getRemainingDays() {
        if (deletedAt == null) return null;
        long days = 30 - java.time.temporal.ChronoUnit.DAYS.between(deletedAt, LocalDateTime.now());
        return Math.max(0, days);
    }

    public StockRecord() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public MedicalItem getItem() { return item; }
    public void setItem(MedicalItem item) { this.item = item; }

    public StockType getType() { return type; }
    public void setType(StockType type) { this.type = type; }

    public Long getQuantity() { return quantity; }
    public void setQuantity(Long quantity) { this.quantity = quantity; }

    public LocalDateTime getRecordTime() { return recordTime; }
    public void setRecordTime(LocalDateTime recordTime) { this.recordTime = recordTime; }

    public String getOperator() { return operator; }
    public void setOperator(String operator) { this.operator = operator; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public String getBatchNo() { return batchNo; }
    public void setBatchNo(String batchNo) { this.batchNo = batchNo; }

    public LocalDate getExpirationDate() { return expirationDate; }
    public void setExpirationDate(LocalDate expirationDate) { this.expirationDate = expirationDate; }

    public Boolean getDeleted() { return deleted; }
    public void setDeleted(Boolean deleted) { this.deleted = deleted; }

    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
}
