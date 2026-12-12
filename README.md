# 简账 Ledger

一个**完全离线**的个人记账应用，同时提供 Android 原生端和桌面端。

- 不上传、不登录、不联网：Android 端连 `INTERNET` 权限都没有声明
- 数据只存在本地 SQLite 文件里，随时可以整份拷走
- CSV 导出/导入，数据永远属于用户
- 界面极简：没有动画、没有花哨图表，只有账

## 功能

| 功能 | Android | 桌面 |
|---|---|---|
| 录入收支（金额 / 分类 / 备注 / 日期） | ✅ | ✅ |
| 内置分类 + 自定义分类增改删 | ✅ | ✅ |
| 月度汇总（收入 / 支出 / 结余） | ✅ | ✅ |
| 简易饼图 + 分类图例 | ✅ | ✅ |
| 搜索、按月份筛选 | ✅ | ✅ |
| CSV 导出 / 导入 | ✅ | ✅ |

## 截图

| Android | 桌面 |
|---|---|
| ![Android](screenshots/android-main.png) | ![桌面](screenshots/desktop-main.png) |

## 目录结构

```
ledger/
├── build.gradle.kts               根构建脚本（只声明插件版本）
├── settings.gradle.kts            模块声明
├── gradle.properties
├── gradle/wrapper/                Gradle 9.0 wrapper
├── screenshots/                   界面截图（README 引用）
├── README.md
├── LICENSE
│
├── core/                          ★ 纯 Kotlin JVM 模块，两端共用
│   ├── build.gradle.kts
│   ├── src/main/kotlin/com/ledger/core/
│   │   ├── model/
│   │   │   ├── Money.kt              金额换算（元 <-> 分），杜绝浮点误差
│   │   │   ├── Category.kt           分类模型 + 收支类型枚举
│   │   │   ├── Transaction.kt        流水模型
│   │   │   └── DefaultCategories.kt  内置分类（两端同一份）
│   │   ├── repo/
│   │   │   └── LedgerRepository.kt   仓库接口（数据层契约）
│   │   ├── stats/
│   │   │   └── MonthlyStats.kt       月度汇总 + 分类占比（纯函数）
│   │   └── csv/
│   │       └── CsvCodec.kt           CSV 编解码（RFC 4180 转义）
│   └── src/test/kotlin/              23 个单元测试（金额 / 统计 / CSV）
│
├── android-app/                   ★ Android 原生（Kotlin + XML）
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml       无网络权限、无存储权限
│       ├── java/com/ledger/android/
│       │   ├── data/                 数据层
│       │   │   ├── LedgerDbHelper.kt             建表 / 升级 / 内置分类种子
│       │   │   ├── CategoryDao.kt                分类 SQL
│       │   │   ├── TransactionDao.kt             流水 SQL（按月 / 搜索）
│       │   │   └── AndroidLedgerRepository.kt    仓库实现（业务规则）
│       │   └── ui/                   界面层
│       │       ├── MainActivity.kt               月份、汇总、搜索、列表
│       │       ├── CategoryActivity.kt           分类管理
│       │       ├── TransactionDialog.kt          新增/编辑流水
│       │       ├── TransactionAdapter.kt
│       │       └── PieChartView.kt               自绘饼图 + 图例（无图表库）
│       └── res/
│           ├── layout/               activity_main / dialog_transaction / ...
│           ├── values/               strings / colors / themes
│           └── drawable/             圆角卡片、图标
│
└── desktop-app/                   ★ 桌面端（Kotlin + Swing）
    ├── build.gradle.kts
    └── src/main/kotlin/com/ledger/desktop/
        ├── data/JdbcLedgerRepository.kt   JDBC + sqlite-jdbc 实现
        ├── ui/MainFrame.kt                主窗口（月份 / 汇总 / 饼图 / 表格）
        ├── ui/TransactionDialog.kt        新增/编辑
        ├── ui/CategoryDialog.kt           分类管理
        ├── ui/PieChartPanel.kt            饼图 + 图例（Java2D）
        ├── ui/TransactionTableModel.kt
        └── Main.kt                        启动界面 / 自检 / 截图三种模式
```

## 分层

```
UI 层（Activity / Dialog / View / Swing Window）
   ↓ 只依赖接口
业务层（LedgerRepository 实现 + MonthlyStats）
   ↓
数据层（SQLiteOpenHelper + DAO / JDBC）
   ↓
SQLite 文件（ledger.db）
```

- **core** 里没有任何 Android API，所以桌面端能直接复用
- 统计逻辑（`MonthlyStats`）是纯函数，输入当月流水、输出汇总，方便单测
- 金额全程用「分」的 `Long`，只在输入/展示时转换

## 数据库

```sql
CREATE TABLE categories (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    type INTEGER NOT NULL,          -- 0 支出 / 1 收入
    color INTEGER NOT NULL DEFAULT 0,
    builtin INTEGER NOT NULL DEFAULT 0,
    sort_order INTEGER NOT NULL DEFAULT 0,
    UNIQUE(name, type)
);

CREATE TABLE transactions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    amount_cents INTEGER NOT NULL CHECK(amount_cents > 0),
    type INTEGER NOT NULL,
    category_id INTEGER NOT NULL REFERENCES categories(id),
    note TEXT NOT NULL DEFAULT '',
    date TEXT NOT NULL,             -- YYYY-MM-DD
    created_at INTEGER NOT NULL
);
```

两端表结构完全一致，账本文件可以直接互相拷贝。

## CSV 格式

```csv
date,type,category,amount,note
2026-12-12,支出,餐饮,35.50,午饭
2026-12-12,收入,工资,12000.00,月薪
```

- `type` 导出为中文，导入时也接受 `expense` / `income`
- 含逗号、引号、换行的字段按 RFC 4180 加引号
- 导出文件带 UTF-8 BOM，Excel 直接打开不乱码

## 构建与运行

环境：JDK 17、Android SDK（compileSdk 36）。

```bash
# Android
./gradlew :android-app:assembleDebug
./gradlew :android-app:installDebug

# 桌面端：图形界面（默认使用 ~/.ledger/ledger.db）
./gradlew :desktop-app:run

# 桌面端：数据层自检
./gradlew :desktop-app:run --args="--demo"

# 桌面端：写入演示数据 / 渲染界面截图
./gradlew :desktop-app:run --args="--seed"
./gradlew :desktop-app:run --args="--snapshot out.png"

# 单元测试
./gradlew :core:test
```

> `android-app/build.gradle.kts` 里用了一个固定的签名配置；
> 换成自己的 keystore 或删掉 `signingConfigs` 用默认 debug 签名即可。

## 测试

`core/src/test` 下有 23 个单元测试：

- `MoneyTest`：金额解析/格式化的边界（小数位、千分位、非法输入、负数、带符号输出）
- `MonthlyStatsTest`：收支求和、分类合并排序、占比、负结余
- `CsvCodecTest`：往返一致、引号/逗号/换行转义、英文类型兼容、错误行跳过

```bash
./gradlew :core:test
```

## 隐私

- 没有网络权限，也没有任何第三方统计/广告 SDK
- 没有账号系统，没有云同步
- 卸载应用或删除 `ledger.db` 即彻底删除数据

## License

MIT
