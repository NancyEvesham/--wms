package com.medical.inventory.service;

import com.medical.inventory.entity.Category;
import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.repository.CategoryRepository;
import com.medical.inventory.repository.MedicalItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class MedicalItemService {

    private final MedicalItemRepository itemRepository;
    private final CategoryRepository categoryRepository;

    public MedicalItemService(MedicalItemRepository itemRepository, CategoryRepository categoryRepository) {
        this.itemRepository = itemRepository;
        this.categoryRepository = categoryRepository;
    }

    public List<MedicalItem> findAll() {
        return itemRepository.findAllByOrderByUpdateTimeDesc();
    }

    public List<MedicalItem> search(String keyword, Long categoryId) {
        return itemRepository.search(keyword, categoryId);
    }

    public Optional<MedicalItem> findById(Long id) {
        return itemRepository.findById(id);
    }

    public List<MedicalItem> findLowStock() {
        return itemRepository.findLowStockItems();
    }

    public long count() {
        return itemRepository.count();
    }

    public List<MedicalItem> findExpiringItems(int days) {
        java.time.LocalDate today = java.time.LocalDate.now();
        return itemRepository.findExpiringItems(today, today.plusDays(days));
    }

    @Transactional
    public MedicalItem save(MedicalItem item) {
        if (item.getId() == null && itemRepository.existsByItemCode(item.getItemCode())) {
            throw new IllegalArgumentException("物品编号 '" + item.getItemCode() + "' 已存在");
        }
        if (item.getId() != null && itemRepository.existsByItemCodeAndIdNot(item.getItemCode(), item.getId())) {
            throw new IllegalArgumentException("物品编号 '" + item.getItemCode() + "' 已存在");
        }
        return itemRepository.save(item);
    }

    @Transactional
    public void deleteById(Long id) {
        itemRepository.deleteById(id);
    }

    @Transactional
    public int batchUpdateCategory(List<Long> ids, Long categoryId) {
        Category category = null;
        if (categoryId != null && categoryId > 0) {
            category = categoryRepository.findById(categoryId).orElse(null);
        }
        List<MedicalItem> items = itemRepository.findAllById(ids);
        for (MedicalItem item : items) {
            item.setCategory(category);
        }
        itemRepository.saveAll(items);
        return items.size();
    }
}
