# 医疗物品库存管理系统

Spring Boot 3 + Thymeleaf + H2 嵌入式数据库 + Bootstrap 5 构建的轻量级医疗物品库存管理系统。

## 特性

- **零安装** — 内置 Java 21 JRE，双击 `start.bat` 即可运行
- **数据持久化** — 数据库独立存储在 `C:\medical-inventory-data\`，版本升级替换 JAR 即可，数据自动保留
- **自动迁移** — 启动时自动检测并执行数据库结构升级，无需手动操作
- **品类管理** — 医疗物品品类增删改，品类级库存预警阈值
- **物品管理** — 物品编号、名称、规格、品牌、厂家、单位、注册证号、批号、有效期、捏合码
- **个性化预警** — 每个物品可独立设置库存预警阈值
- **出入库** — 入库/出库操作，批号校验，有效期管理，联想搜索
- **智能联想** — 添加物品时输入关键词自动匹配已有物品，选中后一键补齐信息
- **批量操作** — 批量设置物品品类
- **Excel 导入** — 支持批量导入物品和出入库记录（.xlsx/.xls）
- **软删除** — 记录删除后 30 天倒计时自动永久清理

## 快速开始

```bash
# 双击启动
start.bat

# 浏览器访问
http://localhost:8091
```

关闭命令行窗口即可停止服务。

## 技术栈

| 技术 | 说明 |
|------|------|
| Spring Boot 3.2.5 | 应用框架 |
| Thymeleaf | 模板引擎 |
| H2 Database | 嵌入式数据库（MySQL 兼容模式） |
| Bootstrap 5.3 | 前端 UI |
| Apache POI | Excel 导入导出 |
| Java 21 | 运行环境 |

## 数据存储

数据库文件固定存储在 `C:\medical-inventory-data\medical-inventory.mv.db`，与程序目录完全分离。无论程序解压到何处，数据始终在 C 盘同一位置。

### 备份与恢复

- **备份**：复制 `C:\medical-inventory-data\` 整个目录
- **恢复**：将备份目录覆盖回原位置

### 版本升级

1. 关闭当前运行的程序
2. 将新版 `medical-inventory.jar` 替换旧版
3. 双击 `start.bat` 启动
4. 系统自动检测并完成数据库升级，旧数据完整保留

## 端口配置

默认端口 8091。如端口被占用，在 `start.bat` 同级目录创建 `application.yml`：

```yaml
server:
  port: 8092
```

或设置环境变量 `set APP_PORT=8092`。

## 项目结构

```
medical-inventory/
├── src/
│   └── main/
│       ├── java/com/medical/inventory/
│       │   ├── controller/    # 控制器
│       │   ├── entity/        # 实体类
│       │   ├── repository/    # 数据访问层
│       │   └── service/       # 业务逻辑层
│       └── resources/
│           ├── templates/     # Thymeleaf 模板
│           ├── application.yml
│           └── schema.sql
├── medical-inventory-package/ # 打包输出目录
└── pom.xml
```

## 构建

```bash
mvn clean package -DskipTests
# 输出：target/medical-inventory-1.0.0.jar
```

## License

MIT
