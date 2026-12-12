package com.ledger.desktop.i18n

import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Properties

/**
 * 桌面端极简多语言支持。
 *
 * 没有引入 ResourceBundle：文案量不大，用两张表最直观，
 * 切换语言时保存到本地设置文件，重建主窗口即可生效。
 */
object Lang {

    private val file: File = File(System.getProperty("user.home"), ".ledger/settings.properties")

    /** 当前语言：zh / en */
    var code: String = "zh"
        private set

    fun load() {
        code = runCatching {
            if (!file.exists()) return@runCatching "zh"
            val props = Properties().apply { file.inputStream().use { load(it) } }
            val value = props.getProperty("lang", "zh")
            if (value == "en" || value == "zh") value else "zh"
        }.getOrDefault("zh")
    }

    fun save(newCode: String) {
        code = newCode
        runCatching {
            file.parentFile?.mkdirs()
            val props = Properties().apply { setProperty("lang", newCode) }
            file.outputStream().use { props.store(it, "ledger settings") }
        }
    }

    val isEnglish: Boolean get() = code == "en"

    fun monthFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern(if (isEnglish) "MMM yyyy" else "yyyy年M月")

    fun dateFormatter(): DateTimeFormatter =
        DateTimeFormatter.ofPattern(if (isEnglish) "yyyy-MM-dd" else "yyyy-MM-dd")
}

/** 文案表：zh / en */
object Str {
    private val zh = mapOf(
        "app_title" to "简账",
        "income" to "收入",
        "expense" to "支出",
        "balance" to "结余",
        "categories" to "分类",
        "import_csv" to "导入 CSV",
        "export_csv" to "导出 CSV",
        "donate" to "赞赏",
        "language" to "语言",
        "add_record" to "记一笔",
        "search_hint" to "搜索备注或分类",
        "status_count" to "共 %d 条记录",
        "pie" to "饼图",
        "bar" to "柱状图",
        "no_expense" to "暂无支出数据",
        "no_note" to "无备注",
        "col_date" to "日期",
        "col_type" to "类型",
        "col_category" to "分类",
        "col_amount" to "金额",
        "col_note" to "备注",
        "save" to "保存",
        "cancel" to "取消",
        "delete" to "删除",
        "edit" to "编辑",
        "close" to "关闭",
        "category_manage" to "分类管理",
        "add_category" to "新增分类",
        "rename_category" to "改名",
        "type" to "类型",
        "category_name" to "名称",
        "category_type" to "类型",
        "invalid_amount" to "请输入正确的金额",
        "invalid_date" to "日期格式应为 YYYY-MM-DD",
        "please_add_category" to "请先添加分类",
        "save_failed" to "保存失败",
        "delete_confirm" to "删除这条记录？",
        "delete_category_confirm" to "删除分类「%s」？",
        "builtin_tip" to "内置分类不能删除",
        "category_in_use" to "该分类下还有记录，不能删除",
        "rename_failed" to "改名失败",
        "add_failed" to "新增失败",
        "export_done" to "已导出到\n%s",
        "export_failed" to "导出失败",
        "import_failed" to "导入失败",
        "import_result_title" to "导入结果",
        "import_result" to "成功 %d 条，跳过 %d 条",
        "donate_tip" to "此软件完全免费开源，所有功能无需捐赠即可正常使用。如果你觉得它帮到了你，愿意的话可以扫码表达一下心意，你的支持会成为持续维护与更新的动力～",
        "confirm" to "确认",
        "done" to "完成",
        "error" to "错误",
        "tip" to "提示",
        "lang_zh" to "中文",
        "lang_en" to "English",
        "lang_title" to "选择语言",
    )

    private val en = mapOf(
        "app_title" to "Ledger",
        "income" to "Income",
        "expense" to "Expense",
        "balance" to "Balance",
        "categories" to "Categories",
        "import_csv" to "Import CSV",
        "export_csv" to "Export CSV",
        "donate" to "Donate",
        "language" to "Language",
        "add_record" to "Add record",
        "search_hint" to "Search note or category",
        "status_count" to "%d records",
        "pie" to "Pie",
        "bar" to "Bar",
        "no_expense" to "No expense data",
        "no_note" to "No note",
        "col_date" to "Date",
        "col_type" to "Type",
        "col_category" to "Category",
        "col_amount" to "Amount",
        "col_note" to "Note",
        "save" to "Save",
        "cancel" to "Cancel",
        "delete" to "Delete",
        "edit" to "Edit",
        "close" to "Close",
        "category_manage" to "Categories",
        "add_category" to "New category",
        "rename_category" to "Rename",
        "type" to "Type",
        "category_name" to "Name",
        "category_type" to "Type",
        "invalid_amount" to "Enter a valid amount",
        "invalid_date" to "Date should be YYYY-MM-DD",
        "please_add_category" to "Add a category first",
        "save_failed" to "Save failed",
        "delete_confirm" to "Delete this record?",
        "delete_category_confirm" to "Delete category \"%s\"?",
        "builtin_tip" to "Built-in categories cannot be deleted",
        "category_in_use" to "This category still has records",
        "rename_failed" to "Rename failed",
        "add_failed" to "Add failed",
        "export_done" to "Exported to\n%s",
        "export_failed" to "Export failed",
        "import_failed" to "Import failed",
        "import_result_title" to "Import result",
        "import_result" to "Imported %d, skipped %d",
        "donate_tip" to "This app is completely free and open source, and every feature works without donating. If it helped you and you would like to say thanks, you can scan the code — your support keeps the project maintained and updated.",
        "confirm" to "Confirm",
        "done" to "Done",
        "error" to "Error",
        "tip" to "Notice",
        "lang_zh" to "中文",
        "lang_en" to "English",
        "lang_title" to "Choose language",
    )

    fun t(key: String): String = (if (Lang.isEnglish) en else zh)[key] ?: key

    fun f(key: String, vararg args: Any?): String = String.format(t(key), *args)
}
