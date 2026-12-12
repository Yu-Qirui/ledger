package com.ledger.android.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.ledger.android.R
import com.ledger.android.data.AndroidLedgerRepository
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 新增 / 编辑一条流水的对话框。
 *
 * 按类型切换分类列表；保存前做金额与分类校验，
 * 校验不通过时对话框不关闭（通过 setOnShowListener 接管按钮点击）。
 */
object TransactionDialog {

    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")

    fun show(
        activity: Activity,
        repo: AndroidLedgerRepository,
        existing: Transaction?,
        defaultDate: LocalDate,
        scope: CoroutineScope,
        onSaved: () -> Unit,
    ) {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_transaction, null)
        val rgType: RadioGroup = view.findViewById(R.id.rgType)
        val rbExpense = view.findViewById<android.widget.RadioButton>(R.id.rbExpense)
        val etAmount: EditText = view.findViewById(R.id.etAmount)
        val spCategory: Spinner = view.findViewById(R.id.spCategory)
        val btnDate: Button = view.findViewById(R.id.btnDate)
        val etNote: EditText = view.findViewById(R.id.etNote)

        var selectedDate = existing?.date ?: defaultDate
        var categories: List<Category> = emptyList()
        var currentType = existing?.type ?: CategoryType.EXPENSE

        fun refreshCategories(type: CategoryType) {
            currentType = type
            categories = runCatching { repo.listCategories() }
                .getOrDefault(emptyList())
                .filter { it.type == type }
            val names = categories.map { it.name }
            spCategory.adapter = ArrayAdapter(
                activity,
                android.R.layout.simple_spinner_dropdown_item,
                names,
            )
            existing?.let { item ->
                val index = categories.indexOfFirst { it.id == item.categoryId }
                if (index >= 0) spCategory.setSelection(index)
            }
        }

        rgType.setOnCheckedChangeListener { _, checkedId ->
            refreshCategories(if (checkedId == R.id.rbIncome) CategoryType.INCOME else CategoryType.EXPENSE)
        }
        rbExpense.isChecked = currentType == CategoryType.EXPENSE
        refreshCategories(currentType)

        fun updateDateButton() {
            btnDate.text = selectedDate.format(DATE_FORMAT)
        }
        updateDateButton()
        btnDate.setOnClickListener {
            DatePickerDialog(
                activity,
                { _, year, month, day -> selectedDate = LocalDate.of(year, month + 1, day); updateDateButton() },
                selectedDate.year,
                selectedDate.monthValue - 1,
                selectedDate.dayOfMonth,
            ).show()
        }

        existing?.let {
            etAmount.setText(Money.formatCents(it.amountCents))
            etNote.setText(it.note)
        }

        val builder = AlertDialog.Builder(activity)
            .setTitle(if (existing == null) R.string.add_record else R.string.save)
            .setView(view)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
        if (existing != null) {
            builder.setNeutralButton(R.string.delete) { _, _ ->
                scope.launch {
                    withContext(Dispatchers.IO) { repo.deleteTransaction(existing.id) }
                    onSaved()
                }
            }
        }

        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val amount = Money.parseYuanToCents(etAmount.text.toString())
                if (amount == null || amount <= 0) {
                    Toast.makeText(activity, R.string.invalid_amount, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val category = categories.getOrNull(spCategory.selectedItemPosition)
                    ?: run {
                        Toast.makeText(activity, "请先添加分类", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                val record = Transaction(
                    id = existing?.id ?: 0L,
                    type = currentType,
                    categoryId = category.id,
                    categoryName = category.name,
                    amountCents = amount,
                    note = etNote.text.toString().trim(),
                    date = selectedDate,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                )
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                scope.launch {
                    val error = withContext(Dispatchers.IO) {
                        runCatching {
                            if (existing == null) repo.addTransaction(record)
                            else repo.updateTransaction(record)
                        }.exceptionOrNull()
                    }
                    if (error == null) {
                        dialog.dismiss()
                        onSaved()
                    } else {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        Toast.makeText(activity, error.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        dialog.show()
    }
}
