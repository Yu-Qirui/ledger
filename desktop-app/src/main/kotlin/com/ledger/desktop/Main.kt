package com.ledger.desktop

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import com.ledger.desktop.data.JdbcLedgerRepository
import com.ledger.desktop.i18n.Lang
import com.ledger.desktop.ui.MainFrame
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * 桌面端入口。
 *
 * 用法：
 *   ./gradlew :desktop-app:run                         启动图形界面
 *   ./gradlew :desktop-app:run --args="--demo"         数据层自检（打印汇总）
 *   ./gradlew :desktop-app:run --args="--demo /tmp/x.db"
 *   ./gradlew :desktop-app:run --args="--snapshot out.png"  渲染主界面截图
 *
 * 数据库默认放在 `~/.ledger/ledger.db`，与 Android 端表结构一致。
 */
fun main(args: Array<String>) {
    Lang.load()
    val demo = args.contains("--demo")
    val seed = args.contains("--seed")
    val snapshotIndex = args.indexOf("--snapshot")
    val snapshotFile = if (snapshotIndex >= 0) args.getOrNull(snapshotIndex + 1) else null
    val dbArg = args.firstOrNull { !it.startsWith("--") && it != snapshotFile }
    val dbFile = File(dbArg ?: defaultDbPath())
    dbFile.parentFile?.mkdirs()

    val repo = JdbcLedgerRepository(dbFile)
    when {
        seed -> {
            try {
                runSeed(repo)
            } finally {
                repo.close()
            }
        }
        demo -> {
            try {
                runDemo(repo, dbFile)
            } finally {
                repo.close()
            }
        }
        snapshotFile != null -> {
            try {
                runSnapshot(repo, File(snapshotFile), args.contains("--bar"))
            } finally {
                repo.close()
            }
        }
        else -> {
            Runtime.getRuntime().addShutdownHook(Thread { runCatching { repo.close() } })
            SwingUtilities.invokeLater {
                runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
                MainFrame(repo).isVisible = true
            }
        }
    }
}

private fun defaultDbPath(): String =
    System.getProperty("user.home") + File.separator + ".ledger" + File.separator + "ledger.db"

/** 数据层自检：不弹界面，直接验证增删改查、统计与 CSV */
private fun runDemo(repo: JdbcLedgerRepository, dbFile: File) {
    val month = YearMonth.now()
    println("账本文件：${dbFile.absolutePath}")
    val categories = repo.listCategories()
    println("分类数：${categories.size}")

    val food = categories.first { it.name == "餐饮" && it.type == CategoryType.EXPENSE }
    val salary = categories.first { it.name == "工资" && it.type == CategoryType.INCOME }

    val firstId = repo.addTransaction(
        Transaction(
            type = CategoryType.EXPENSE,
            categoryId = food.id,
            amountCents = Money.parseYuanToCents("35.50")!!,
            note = "午饭",
            date = LocalDate.now(),
        )
    )
    repo.addTransaction(
        Transaction(
            type = CategoryType.INCOME,
            categoryId = salary.id,
            amountCents = Money.parseYuanToCents("12000")!!,
            note = "月薪",
            date = LocalDate.now(),
        )
    )
    println("新增记录 id=$firstId")

    val loaded = repo.getTransaction(firstId) ?: error("记录不存在")
    repo.updateTransaction(loaded.copy(note = "午饭（已改）", amountCents = 4200))
    println("修改后：${repo.getTransaction(firstId)?.note} ${Money.formatCents(4200)}")

    val summary = repo.monthlySummary(month)
    println("== $month 汇总 ==")
    println("收入：${Money.formatCents(summary.incomeCents)}")
    println("支出：${Money.formatCents(summary.expenseCents)}")
    println("结余：${Money.formatSigned(summary.balanceCents)}")
    summary.expenseSlices.forEach {
        println("  ${it.categoryName}  ${Money.formatCents(it.cents)}  ${(it.ratio * 100).toInt()}%")
    }

    println("搜索「午饭」：${repo.listTransactions(month, "午饭").size} 条")

    val csvFile = File(dbFile.parentFile, "export-${month}.csv")
    csvFile.writeText(repo.exportCsv(month), Charsets.UTF_8)
    println("已导出 CSV：${csvFile.absolutePath}")

    repo.deleteTransaction(firstId)
    println("删除后记录数：${repo.listTransactions(month, null).size}")
}

/** 渲染主界面到 PNG（不需要人工截屏，也便于写文档/CI 校验） */
private fun runSnapshot(repo: JdbcLedgerRepository, out: File, showBar: Boolean = false) {
    SwingUtilities.invokeAndWait {
        runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
        val frame = MainFrame(repo)
        if (showBar) frame.showBarChart()
        frame.isVisible = true
        frame.toFront()
        frame.requestFocus()
        // 等待布局与首次绘制完成
        Thread.sleep(800)
        // 离屏渲染：printAll 会按子组件顺序绘制，避免 paint() 的重影
        val image = java.awt.image.BufferedImage(
            frame.width, frame.height, java.awt.image.BufferedImage.TYPE_INT_RGB,
        )
        val g = image.createGraphics()
        g.color = frame.background ?: java.awt.Color.WHITE
        g.fillRect(0, 0, image.width, image.height)
        frame.printAll(g)
        g.dispose()
        javax.imageio.ImageIO.write(image, "png", out)
        println("已保存界面截图：${out.absolutePath}")
        frame.dispose()
    }
    System.exit(0)
}

/** 写入演示数据（仅用于截图/试用；会清空当前账本） */
private fun runSeed(repo: JdbcLedgerRepository) {
    val month = YearMonth.now()
    val categories = repo.listCategories().associateBy { it.name to it.type }
    fun cat(name: String, type: CategoryType) = categories.getValue(name to type)

    data class Row(val day: Int, val type: CategoryType, val category: String, val yuan: String, val note: String)

    val rows = listOf(
        Row(1, CategoryType.EXPENSE, "餐饮", "35.50", "午饭"),
        Row(2, CategoryType.EXPENSE, "交通", "6.00", "地铁"),
        Row(5, CategoryType.EXPENSE, "购物", "199.00", "日用品"),
        Row(8, CategoryType.EXPENSE, "娱乐", "45.00", "电影"),
        Row(10, CategoryType.INCOME, "工资", "12000.00", "月薪"),
        Row(12, CategoryType.INCOME, "奖金", "500.00", "项目奖"),
    )

    // 清空旧数据后写入
    repo.listTransactions(null, null).forEach { repo.deleteTransaction(it.id) }
    for (row in rows) {
        repo.addTransaction(
            Transaction(
                type = row.type,
                categoryId = cat(row.category, row.type).id,
                amountCents = Money.parseYuanToCents(row.yuan)!!,
                note = row.note,
                date = month.atDay(row.day),
            )
        )
    }
    println("已写入 ${rows.size} 条演示数据")
}
