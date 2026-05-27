package com.medical.inventory.controller;

import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.entity.StockRecord.StockType;
import com.medical.inventory.service.MedicalItemService;
import com.medical.inventory.service.StockRecordService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Controller
@RequestMapping("/records")
public class StockController {

    private final StockRecordService recordService;
    private final MedicalItemService itemService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public StockController(StockRecordService recordService, MedicalItemService itemService) {
        this.recordService = recordService;
        this.itemService = itemService;
    }

    private void addItemsJson(Model model) {
        List<MedicalItem> items = itemService.findAll();
        java.util.Map<Long, java.util.List<String>> recordBatchNos = recordService.getBatchNosByItem();
        List<Map<String, Object>> simple = new ArrayList<>();
        for (MedicalItem item : items) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", item.getId());
            m.put("name", item.getName());
            m.put("itemCode", item.getItemCode());
            m.put("stock", item.getStock());
            // 合并物品批号和出入库记录中的批号，用于搜索匹配
            StringBuilder batchNos = new StringBuilder();
            if (item.getBatchNo() != null && !item.getBatchNo().isBlank()) {
                batchNos.append(item.getBatchNo());
            }
            java.util.List<String> recNos = recordBatchNos.getOrDefault(item.getId(), java.util.Collections.emptyList());
            for (String bn : recNos) {
                if (!bn.equals(item.getBatchNo())) {
                    if (batchNos.length() > 0) batchNos.append(' ');
                    batchNos.append(bn);
                }
            }
            m.put("batchNo", batchNos.toString());
            m.put("expirationDate", item.getExpirationDate() != null ? item.getExpirationDate().toString() : "");
            simple.add(m);
        }
        try {
            model.addAttribute("itemsJson", objectMapper.writeValueAsString(simple));
        } catch (Exception e) {
            model.addAttribute("itemsJson", "[]");
        }
        model.addAttribute("items", items);
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long itemId,
                       @RequestParam(required = false) StockType type,
                       @RequestParam(required = false) String batchNo,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate expStart,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate expEnd,
                       Model model) {
        model.addAttribute("records", recordService.search(itemId, type,
                batchNo != null && !batchNo.isBlank() ? batchNo.trim() : null,
                expStart, expEnd));
        model.addAttribute("items", itemService.findAll());
        model.addAttribute("itemId", itemId);
        model.addAttribute("type", type);
        model.addAttribute("batchNo", batchNo);
        model.addAttribute("expStart", expStart);
        model.addAttribute("expEnd", expEnd);
        addItemsJson(model);
        return "records/list";
    }

    @GetMapping("/in")
    public String inboundForm(Model model) {
        addItemsJson(model);
        model.addAttribute("actionType", "IN");
        return "records/form";
    }

    @GetMapping("/out")
    public String outboundForm(Model model) {
        addItemsJson(model);
        model.addAttribute("actionType", "OUT");
        return "records/form";
    }

    @PostMapping("/process")
    public String process(@RequestParam Long itemId,
                          @RequestParam String actionType,
                          @RequestParam long quantity,
                          @RequestParam String operator,
                          @RequestParam(required = false) String remark,
                          @RequestParam String batchNo,
                          @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate expirationDate,
                          RedirectAttributes ra) {
        try {
            StockType type = StockType.valueOf(actionType);
            recordService.processStock(itemId, type, quantity, operator, remark != null ? remark : "", batchNo, expirationDate);
            String typeName = type == StockType.IN ? "入库" : "出库";
            ra.addFlashAttribute("success", typeName + "操作成功！数量：" + quantity);
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/records";
    }

    @GetMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            recordService.softDelete(id);
            ra.addFlashAttribute("success", "记录已标记删除（不可逆操作）");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/records";
    }

    @GetMapping("/edit/{id}")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("record", recordService.findById(id));
        addItemsJson(model);
        return "records/edit";
    }

    @PostMapping("/batch-delete")
    public String batchDelete(@RequestParam List<Long> ids, RedirectAttributes ra) {
        try {
            int count = recordService.batchSoftDelete(ids);
            ra.addFlashAttribute("success", "已批量删除 " + count + " 条记录（不可逆操作）");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/records";
    }

    @PostMapping("/update")
    public String update(@RequestParam Long id,
                         @RequestParam Long itemId,
                         @RequestParam String actionType,
                         @RequestParam long quantity,
                         @RequestParam String operator,
                         @RequestParam(required = false) String remark,
                         @RequestParam String batchNo,
                         @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate expirationDate,
                         @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime recordTime,
                         RedirectAttributes ra) {
        try {
            recordService.update(id, itemId, actionType, quantity, operator, remark, batchNo, expirationDate, recordTime);
            ra.addFlashAttribute("success", "记录更新成功");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/records";
    }
}
