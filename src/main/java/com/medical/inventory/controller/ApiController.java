package com.medical.inventory.controller;

import com.medical.inventory.service.StockRecordService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class ApiController {

    private final StockRecordService recordService;

    public ApiController(StockRecordService recordService) {
        this.recordService = recordService;
    }

    @GetMapping("/api/monthly-stats")
    public List<Map<String, Object>> monthlyStats() {
        return recordService.getMonthlyStats();
    }

    @GetMapping("/api/monthly-outbound-by-item")
    public List<Map<String, Object>> monthlyOutboundByItem() {
        java.time.LocalDate now = java.time.LocalDate.now();
        return recordService.getMonthlyOutboundByItem(now.getYear(), now.getMonthValue());
    }

    @GetMapping("/api/monthly-item-stats")
    public Map<String, Object> monthlyItemStats() {
        java.time.LocalDate now = java.time.LocalDate.now();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("month", now.getYear() + "-" + String.format("%02d", now.getMonthValue()));
        result.put("inbound", recordService.getMonthlyInboundByItem(now.getYear(), now.getMonthValue()));
        result.put("outbound", recordService.getMonthlyOutboundByItem(now.getYear(), now.getMonthValue()));
        return result;
    }
}
