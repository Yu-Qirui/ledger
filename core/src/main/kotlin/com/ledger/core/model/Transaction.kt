package com.ledger.core.model

import java.time.LocalDate

/**
 * 一条收支记录。
 *
 * - [amountCents] 永远是正数，方向由 [type] 决定，统计时再按方向求和
 * - [categoryName] 是查询时联表带出的展示字段，写入时可为空
 * - [createdAt] 是记录创建时间（毫秒），用于同一天内排序
 */
data class Transaction(
    val id: Long = 0L,
    val type: CategoryType,
    val categoryId: Long,
    val categoryName: String = "",
    val amountCents: Long,
    val note: String = "",
    val date: LocalDate,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** 供列表展示的带符号金额 */
    val displayAmount: String
        get() = if (type == CategoryType.INCOME) "+${Money.formatCents(amountCents)}" else "-${Money.formatCents(amountCents)}"
}
