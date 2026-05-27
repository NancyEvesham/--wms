package com.medical.inventory;

import com.medical.inventory.entity.Category;
import com.medical.inventory.entity.MedicalItem;
import com.medical.inventory.entity.StockRecord;
import com.medical.inventory.entity.StockRecord.StockType;
import com.medical.inventory.repository.CategoryRepository;
import com.medical.inventory.repository.MedicalItemRepository;
import com.medical.inventory.repository.StockRecordRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Component
@ConditionalOnProperty(name = "app.mock-data", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements CommandLineRunner {

    private final CategoryRepository categoryRepository;
    private final MedicalItemRepository itemRepository;
    private final StockRecordRepository recordRepository;

    public DataInitializer(CategoryRepository categoryRepository,
                           MedicalItemRepository itemRepository,
                           StockRecordRepository recordRepository) {
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.recordRepository = recordRepository;
    }

    @Override
    public void run(String... args) {
        if (itemRepository.count() > 0) {
            return; // 已有数据，跳过
        }

        Random rand = new Random();

        // ========== 品类 ==========
        Category cat1 = categoryRepository.save(new Category("一次性耗材", "一次性医用口罩、手套、注射器等"));
        Category cat2 = categoryRepository.save(new Category("消毒用品", "酒精、碘伏、洗手液等消毒产品"));
        Category cat3 = categoryRepository.save(new Category("手术器械", "手术刀、剪刀、钳子等手术用具"));
        Category cat4 = categoryRepository.save(new Category("诊断设备", "血压计、体温计、听诊器等诊断工具"));
        Category cat5 = categoryRepository.save(new Category("药品试剂", "检验试剂、急救药品等"));

        List<Category> categories = List.of(cat1, cat2, cat3, cat4, cat5);

        // ========== 物品 ==========
        String[][] itemDefs = {
            {"MC-2024-001", "一次性医用口罩", "17.5×9.5cm 三层", "3M", "3M中国有限公司", "个", "X械注准20202140001", "MH-3M-17.5-001"},
            {"MC-2024-002", "一次性医用手套", "中号 无粉", "科邦", "上海科邦医疗", "套", "X械注准20202140002", "MH-KB-Z-002"},
            {"MC-2024-003", "75%医用酒精", "500ml/瓶", "利尔康", "山东利尔康医疗", "瓶", "X消注准20203010003", null},
            {"MC-2024-004", "碘伏消毒液", "100ml/瓶", "恒健", "广东恒健制药", "瓶", "X消注准20203010004", "MH-HJ-100-004"},
            {"MC-2024-005", "医用棉签", "10cm 竹棒", "华鲁", "山东华鲁医疗", "包", "X械注准20202140005", null},
            {"MC-2024-006", "一次性注射器", "5ml 带针", "双鸽", "上海双鸽实业", "支", "X械注准20203150006", "MH-SG-5-006"},
            {"MC-2024-007", "手术刀片", "11号 碳钢", "金环", "上海金环医疗", "片", "X械注准20202120007", "MH-JH-11-007"},
            {"MC-2024-008", "医用纱布卷", "8cm×600cm", "华鲁", "山东华鲁医疗", "卷", "X械注准20202140008", null},
            {"MC-2024-009", "电子血压计", "上臂式", "欧姆龙", "欧姆龙大连", "台", "X械注准20202070009", "MH-OML-001"},
            {"MC-2024-010", "红外体温计", "额温枪", "鱼跃", "江苏鱼跃医疗", "台", "X械注准20202070010", "MH-YY-TW-010"},
            {"MC-2024-011", "听诊器", "单面", "鱼跃", "江苏鱼跃医疗", "个", "X械注准20202070011", null},
            {"MC-2024-012", "速干手消毒液", "500ml/瓶", "洁芙柔", "上海利康消毒", "瓶", "X消注准20203010012", "MH-JFR-500-012"},
            {"MC-2024-013", "止血钳", "14cm 直头", "金环", "上海金环医疗", "把", "X械注准20202120013", "MH-JH-14-013"},
            {"MC-2024-014", "血糖试纸", "50片/盒", "罗氏", "罗氏诊断产品", "盒", "X械注准20202400014", null},
            {"MC-2024-015", "一次性输液器", "0.7mm 带针", "双鸽", "上海双鸽实业", "根", "X械注准20203150015", "MH-SG-0.7-015"},
        };

        List<MedicalItem> items = new ArrayList<>();
        for (int i = 0; i < itemDefs.length; i++) {
            String[] d = itemDefs[i];
            MedicalItem item = new MedicalItem();
            item.setItemCode(d[0]);
            item.setName(d[1]);
            item.setSpecification(d[2]);
            item.setBrand(d[3]);
            item.setManufacturer(d[4]);
            item.setUnit(d[5]);
            item.setRegistrationCertNo(d[6]);
            item.setCompositeCode(d[7]);
            item.setCategory(categories.get(i % 5));
            item.setPrice(BigDecimal.valueOf(rand.nextDouble() * 200 + 2).setScale(2, java.math.RoundingMode.HALF_UP));
            item.setMinStockThreshold((long) (rand.nextInt(20) + 5));
            // 模拟库存：有些偏低触发预警
            long stock = rand.nextInt(50);
            item.setStock(stock);
            // 批号和有效期
            String batchNo = "B" + (2024001 + i);
            item.setBatchNo(batchNo);
            item.setExpirationDate(LocalDate.now().plusDays(rand.nextInt(365) + 30));
            items.add(itemRepository.save(item));
        }

        // 确保有低库存物品（触发预警）
        MedicalItem low1 = items.get(0);
        low1.setStock(2L);
        low1.setMinStockThreshold(10L);
        itemRepository.save(low1);
        MedicalItem low2 = items.get(4);
        low2.setStock(1L);
        low2.setMinStockThreshold(8L);
        itemRepository.save(low2);
        MedicalItem low3 = items.get(12);
        low3.setStock(0L);
        low3.setMinStockThreshold(5L);
        itemRepository.save(low3);

        // ========== 出入库记录（1-5月） ==========
        String[] operators = {"张医生", "李护士", "王主管", "赵药剂师", "陈主任"};
        String[] months = {"2026-01", "2026-02", "2026-03", "2026-04", "2026-05"};

        for (int m = 0; m < months.length; m++) {
            int recordCount = rand.nextInt(10) + 8; // 每月8-17条记录
            for (int r = 0; r < recordCount; r++) {
                MedicalItem item = items.get(rand.nextInt(items.size()));
                StockType type = rand.nextBoolean() ? StockType.IN : StockType.OUT;
                long qty = rand.nextInt(30) + 1;

                // 出库时确保数量不超过库存（模拟：出库取小值）
                if (type == StockType.OUT) {
                    qty = Math.min(qty, rand.nextInt(15) + 1);
                }

                StockRecord record = new StockRecord();
                record.setItem(item);
                record.setType(type);
                record.setQuantity(qty);
                // 每月中随机日期
                int day = rand.nextInt(28) + 1;
                int hour = rand.nextInt(10) + 8;
                int min = rand.nextInt(60);
                record.setRecordTime(LocalDateTime.of(2026, m + 1, day, hour, min));
                record.setOperator(operators[rand.nextInt(operators.length)]);
                record.setRemark(type == StockType.IN ? "入库验收" : "临床领用");
                record.setBatchNo(item.getBatchNo() + "-" + months[m]);
                if (type == StockType.IN) {
                    record.setExpirationDate(LocalDate.now().plusDays(rand.nextInt(730) + 30));
                }
                record.setDeleted(false);
                recordRepository.save(record);

                // 更新物品库存
                if (type == StockType.IN) {
                    item.setStock(item.getStock() + qty);
                } else {
                    item.setStock(Math.max(0, item.getStock() - qty));
                }
            }
        }

        // 添加几条即将过期的记录（触发效期预警）
        for (int i = 0; i < 5; i++) {
            MedicalItem item = items.get(rand.nextInt(items.size()));
            StockRecord record = new StockRecord();
            record.setItem(item);
            record.setType(StockType.IN);
            record.setQuantity((long) (rand.nextInt(10) + 1));
            record.setRecordTime(LocalDateTime.now().minusDays(rand.nextInt(60) + 10));
            record.setOperator(operators[rand.nextInt(operators.length)]);
            record.setRemark("临近效期批次");
            record.setBatchNo(item.getBatchNo() + "-EXP");
            record.setExpirationDate(LocalDate.now().plusDays(rand.nextInt(80) + 5)); // 5-85天内过期
            record.setDeleted(false);
            recordRepository.save(record);
        }

        // 保存物品最终库存
        itemRepository.saveAll(items);

        System.out.println("=== 模拟数据初始化完成 ===");
        System.out.println("品类: " + categoryRepository.count() + " 个");
        System.out.println("物品: " + itemRepository.count() + " 个");
        System.out.println("记录: " + recordRepository.count() + " 条");
    }
}
