package id.kasaku.app.widget

import id.kasaku.app.data.preferences.AppLanguage

data class WidgetDailyBar(
    val dayLabel: String,
    val amount: Long,
    val isToday: Boolean,
)

data class WidgetPieSlice(
    val label: String,
    val amount: Long,
    val percent: Int,
    val colorInt: Int,
)

data class WidgetSnapshot(
    val language: AppLanguage,
    val monthTitle: String,
    val monthlyExpense: Long,
    val dailyBars: List<WidgetDailyBar>,
    val pieSlices: List<WidgetPieSlice>,
)
