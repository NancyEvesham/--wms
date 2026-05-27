package com.medical.inventory.service;

import com.medical.inventory.entity.Category;
import com.medical.inventory.repository.CategoryRepository;
import com.medical.inventory.repository.MedicalItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final MedicalItemRepository itemRepository;

    public CategoryService(CategoryRepository categoryRepository, MedicalItemRepository itemRepository) {
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
    }

    public List<Category> findAll() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    public Optional<Category> findById(Long id) {
        return categoryRepository.findById(id);
    }

    @Transactional
    public Category save(Category category) {
        if (category.getId() == null && categoryRepository.existsByName(category.getName())) {
            throw new IllegalArgumentException("品类名称 '" + category.getName() + "' 已存在");
        }
        if (category.getId() != null && categoryRepository.existsByNameAndIdNot(category.getName(), category.getId())) {
            throw new IllegalArgumentException("品类名称 '" + category.getName() + "' 已存在");
        }
        return categoryRepository.save(category);
    }

    @Transactional
    public void deleteById(Long id) {
        categoryRepository.deleteById(id);
    }

    /**
     * 品类级别库存预警：按品类汇总库存，返回低于阈值的品类及其总库存
     */
    public List<Map<String, Object>> findLowStockCategories() {
        List<Category> categories = categoryRepository.findAllByOrderByNameAsc();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Category cat : categories) {
            Integer threshold = cat.getMinStockThreshold();
            if (threshold == null) continue;
            Long totalStock = itemRepository.sumStockByCategoryId(cat.getId());
            if (totalStock == null) totalStock = 0L;
            if (totalStock < threshold) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("categoryId", cat.getId());
                map.put("categoryName", cat.getName());
                map.put("totalStock", totalStock);
                map.put("threshold", threshold);
                map.put("itemCount", itemRepository.countByCategoryId(cat.getId()));
                result.add(map);
            }
        }
        return result;
    }
}
