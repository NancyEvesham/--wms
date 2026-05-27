package com.medical.inventory.controller;

import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.service.CategoryService;
import com.medical.inventory.service.ExcelImportService;
import com.medical.inventory.service.MedicalItemService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;

@Controller
@RequestMapping("/items")
public class ItemController {

    private final MedicalItemService itemService;
    private final CategoryService categoryService;
    private final ExcelImportService excelImportService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ItemController(MedicalItemService itemService,
                          CategoryService categoryService,
                          ExcelImportService excelImportService) {
        this.itemService = itemService;
        this.categoryService = categoryService;
        this.excelImportService = excelImportService;
    }

    private void addItemsJson(Model model) {
        List<MedicalItem> items = itemService.findAll();
        List<Map<String, Object>> data = new ArrayList<>();
        for (MedicalItem item : items) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", item.getId());
            m.put("name", item.getName());
            m.put("itemCode", item.getItemCode());
            m.put("specification", item.getSpecification());
            m.put("brand", item.getBrand());
            m.put("manufacturer", item.getManufacturer());
            m.put("unit", item.getUnit());
            m.put("registrationCertNo", item.getRegistrationCertNo());
            m.put("compositeCode", item.getCompositeCode());
            m.put("batchNo", item.getBatchNo());
            m.put("expirationDate", item.getExpirationDate() != null ? item.getExpirationDate().toString() : "");
            m.put("categoryId", item.getCategory() != null ? item.getCategory().getId() : null);
            m.put("categoryName", item.getCategory() != null ? item.getCategory().getName() : "");
            m.put("price", item.getPrice());
            m.put("minStockThreshold", item.getMinStockThreshold());
            m.put("stock", item.getStock());
            data.add(m);
        }
        try {
            model.addAttribute("itemsJson", objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            model.addAttribute("itemsJson", "[]");
        }
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Long categoryId,
                       Model model) {
        model.addAttribute("items", itemService.search(keyword, categoryId));
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("keyword", keyword);
        model.addAttribute("categoryId", categoryId);
        return "items/list";
    }

    @GetMapping("/add")
    public String addForm(Model model) {
        model.addAttribute("item", new MedicalItem());
        model.addAttribute("categories", categoryService.findAll());
        addItemsJson(model);
        return "items/form";
    }

    @GetMapping("/edit/{id}")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("item", itemService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("物品不存在: " + id)));
        model.addAttribute("categories", categoryService.findAll());
        addItemsJson(model);
        return "items/form";
    }

    @GetMapping("/detail/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("item", itemService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("物品不存在: " + id)));
        return "items/detail";
    }

    @PostMapping("/save")
    public String save(@ModelAttribute MedicalItem item,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) Long minStockThreshold,
                       RedirectAttributes ra) {
        try {
            if (categoryId != null) {
                item.setCategory(categoryService.findById(categoryId).orElse(null));
            }
            if (minStockThreshold != null && minStockThreshold >= 0) {
                item.setMinStockThreshold(minStockThreshold);
            }
            itemService.save(item);
            ra.addFlashAttribute("success", "物品保存成功");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/items";
    }

    @GetMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            itemService.deleteById(id);
            ra.addFlashAttribute("success", "物品删除成功");
        } catch (Exception e) {
            ra.addFlashAttribute("error", "删除失败: " + e.getMessage());
        }
        return "redirect:/items";
    }

    @PostMapping("/batch-category")
    @ResponseBody
    public Map<String, Object> batchUpdateCategory(@RequestParam List<Long> ids,
                                                    @RequestParam(required = false) Long categoryId) {
        try {
            int count = itemService.batchUpdateCategory(ids, categoryId);
            return Map.of("success", true, "message", "已更新 " + count + " 个物品的品类");
        } catch (Exception e) {
            return Map.of("success", false, "message", e.getMessage());
        }
    }

    @PostMapping("/import")
    @ResponseBody
    public Map<String, Object> importExcel(@RequestParam("file") MultipartFile file) {
        return excelImportService.importFromExcel(file);
    }
}
