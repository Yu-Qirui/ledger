package com.ledger.android.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.ledger.android.R
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 流水列表适配器：一行显示分类、备注、金额、日期 */
class TransactionAdapter(
    private val onClick: (Transaction) -> Unit,
) : RecyclerView.Adapter<TransactionAdapter.Holder>() {

    private val items = mutableListOf<Transaction>()

    fun submit(list: List<Transaction>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_transaction, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvCategory: TextView = view.findViewById(R.id.tvCategory)
        private val tvNote: TextView = view.findViewById(R.id.tvNote)
        private val tvAmount: TextView = view.findViewById(R.id.tvAmount)
        private val tvDate: TextView = view.findViewById(R.id.tvDate)

        fun bind(item: Transaction) {
            tvCategory.text = item.categoryName
            tvNote.text = item.note.ifBlank { itemView.context.getString(R.string.no_note) }
            tvAmount.text = item.displayAmount
            tvAmount.setTextColor(
                itemView.context.getColor(
                    if (item.type == CategoryType.INCOME) R.color.income else R.color.expense
                )
            )
            tvDate.text = item.date.format(DAY_FORMAT)
            itemView.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")
    }
}
