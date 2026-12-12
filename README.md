# 简账 Ledger

<img src="docs/cover.png" alt="简账 Ledger 封面" width="100%">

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
| 收支双饼图（支出构成 + 收入构成） | ✅ | ✅ |
| 收支柱状图（近 6 个月对比） | ✅ | ✅ |
| 饼图 / 柱状图切换 | ✅ | ✅ |
| 搜索、按月份筛选 | ✅ | ✅ |
| CSV 导出 / 导入 | ✅ | ✅ |
| 语言切换（中文 / English / 跟随系统） | ✅ | ✅ |
| 赞赏码（自愿支持，不影响功能） | ✅ | ✅ |

## 截图

| Android（收支双饼图） | 桌面（饼图） | 桌面（柱状图） |
|---|---|---|
| ![Android](screenshots/android-main.png) | ![桌面饼图](screenshots/desktop-pie.png) | ![桌面柱状图](screenshots/desktop-bar.png) |

## 目录结构

```
ledger/
├── build.gradle.kts / settings.gradle.kts / gradle.properties
├── gradle/wrapper/                Gradle 9.0
├── screenshots/                   界面截图（README 引用）
├── README.md
├── LICENSE
│
├── core/                          ★ 纯 Kotlin JVM，两端共用
│   ├── src/main/kotlin/com/ledger/core/
│   │   ├── model/
│   │   │   ├── Money.kt              金额换算（元 <-> 分），杜绝浮点误差
│   │   │   ├── Category.kt           分类模型 + 收支类型枚举
│   │   │   ├── Transaction.kt        流水模型
│   │   │   └── DefaultCategories.kt  内置分类（两端同一份）
│   │   ├── repo/LedgerRepository.kt  仓库接口（数据层契约）
│   │   ├── stats/MonthlyStats.kt     月度汇总 + 分类占比 + 近 N 月趋势
│   │   └── csv/CsvCodec.kt           CSV 编解码（RFC 4180 转义）
│   └── src/test/kotlin/              25 个单元测试
│
├── android-app/                   ★ Android 原生（Kotlin + XML）
│   ├── src/main/AndroidManifest.xml   无网络权限、无存储权限
│   ├── java/com/ledger/android/
│   │   ├── data/                      SQLiteOpenHelper + DAO + Repository
│   │   └── ui/
│   │       ├── MainActivity.kt        月份、汇总、图表切换、搜索、列表
│   │       ├── CategoryActivity.kt    分类管理
│   │       ├── TransactionDialog.kt   新增/编辑流水
│   │       ├── PieChartView.kt        收支双饼图（自绘）
│   │       ├── BarChartView.kt        近 6 月收支柱状图（自绘）
│   │       └── TransactionAdapter.kt
│   └── res/
│       ├── values/                    中文文案（默认）
│       ├── values-en/                 英文文案
│       ├── layout/                    activity_main / dialog_transaction / ...
│       └── drawable/                  圆角卡片、图标、赞赏码
│
└── desktop-app/                   ★ 桌面端（Kotlin + Swing）
    ├── src/main/kotlin/com/ledger/desktop/
    │   ├── data/JdbcLedgerRepository.kt   JDBC + sqlite-jdbc
    │   ├── i18n/Strings.kt                中英文案 + 记住语言设置
    │   ├── ui/
    │   │   ├── MainFrame.kt               主窗口（图表切换 / 分类 / 赞赏 / 语言）
    │   │   ├── TransactionDialog.kt
    │   │   ├── CategoryDialog.kt
    │   │   ├── PieChartPanel.kt           收支双饼图
    │   │   ├── BarChartPanel.kt           近 6 月柱状图
    │   │   └── TransactionTableModel.kt
    │   └── Main.kt                        启动界面 / 自检 / 截图
    └── src/main/resources/donate_qr.png   赞赏码（打包进 jar）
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
- 统计逻辑（`MonthlyStats`）是纯函数：输入当月流水 → 月度汇总；输入多个月汇总 → 趋势点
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

# 桌面端：数据层自检 / 演示数据 / 渲染界面截图
./gradlew :desktop-app:run --args="--demo"
./gradlew :desktop-app:run --args="--seed"
./gradlew :desktop-app:run --args="--snapshot out.png"          # 饼图
./gradlew :desktop-app:run --args="--snapshot out.png --bar"    # 柱状图

# 单元测试
./gradlew :core:test
```

> `android-app/build.gradle.kts` 里用了一个固定的签名配置；
> 换成自己的 keystore 或删掉 `signingConfigs` 用默认 debug 签名即可。

## 测试

`core/src/test` 下有 25 个单元测试：

- `MoneyTest`：金额解析/格式化的边界（小数位、千分位、非法输入、负数、带符号输出）
- `MonthlyStatsTest`：收支求和、分类合并排序、占比、负结余
- `TrendTest`：近 N 月趋势的顺序与收支数据
- `CsvCodecTest`：往返一致、引号/逗号/换行转义、英文类型兼容、错误行跳过

```bash
./gradlew :core:test
```

## 语言

- 默认跟随系统；Android 端在「··· → 语言」里切换（跟随系统 / 中文 / English），选择会保存在本地
- 桌面端在「语言」按钮里切换，选择写入 `~/.ledger/settings.properties`，重启后保持

## 赞赏

应用内「··· → 赞赏」或桌面端「赞赏」按钮会展示赞赏码。
软件完全免费开源，**所有功能无需捐赠**，赞赏码只是自愿支持。

## 隐私

- 没有网络权限，也没有任何第三方统计/广告 SDK
- 没有账号系统，没有云同步
- 卸载应用或删除 `ledger.db` 即彻底删除数据
- 赞赏码只是一张本地图片，不会发起任何网络请求

## License

MIT
