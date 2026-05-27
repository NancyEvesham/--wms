package com.medical.inventory.controller;

import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.entity.StockRecord;
import com.medical.inventory.service.CategoryService;
import com.medical.inventory.service.MedicalItemService;
import com.medical.inventory.service.StockRecordService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Controller
public class IndexController {

    private final MedicalItemService itemService;
    private final StockRecordService recordService;
    private final CategoryService categoryService;

    public IndexController(MedicalItemService itemService, StockRecordService recordService,
                          CategoryService categoryService) {
        this.itemService = itemService;
        this.recordService = recordService;
        this.categoryService = categoryService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("totalItems", itemService.count());
        model.addAttribute("lowStockItems", itemService.findLowStock());
        model.addAttribute("lowStockCategories", categoryService.findLowStockCategories());
        model.addAttribute("recentRecords", recordService.findRecent());
        model.addAttribute("expiringRecords", buildExpiringList());
        model.addAttribute("dataPath", "C:/medical-inventory-data/");
        return "index";
    }

    private List<Map<String, Object>> buildExpiringList() {
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // 从 stock_record 表查（入库记录的有效期）
        for (StockRecord r : recordService.findExpiring(90)) {
            String key = r.getItem().getItemCode() + "|" + r.getBatchNo();
            if (seen.add(key)) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("itemCode", r.getItem().getItemCode());
                map.put("itemName", r.getItem().getName());
                map.put("itemId", r.getItem().getId());
                map.put("batchNo", r.getBatchNo());
                map.put("expirationDate", r.getExpirationDate());
                map.put("daysLeft", ChronoUnit.DAYS.between(LocalDate.now(), r.getExpirationDate()));
                result.add(map);
            }
        }

        // 从 medical_item 表查（物品本身的有效期）
        for (MedicalItem item : itemService.findExpiringItems(90)) {
            String key = item.getItemCode() + "|" + (item.getBatchNo() != null ? item.getBatchNo() : "");
            if (seen.add(key)) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("itemCode", item.getItemCode());
                map.put("itemName", item.getName());
                map.put("itemId", item.getId());
                map.put("batchNo", item.getBatchNo() != null ? item.getBatchNo() : "-");
                map.put("expirationDate", item.getExpirationDate());
                map.put("daysLeft", ChronoUnit.DAYS.between(LocalDate.now(), item.getExpirationDate()));
                result.add(map);
            }
        }

        result.sort(Comparator.comparing(m -> (LocalDate) m.get("expirationDate")));
        return result;
    }
}
