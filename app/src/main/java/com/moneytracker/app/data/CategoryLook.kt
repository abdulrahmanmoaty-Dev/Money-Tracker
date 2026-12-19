package com.moneytracker.app.data

/** Colours, icons and starter subcategories for categories. */
object CategoryLook {
    /** Colours you can pick from (0xAARRGGBB). */
    val PALETTE: List<Long> = listOf(
        0xFF16A34A, 0xFFF97316, 0xFF2563EB, 0xFFDC2626, 0xFF4F46E5, 0xFF9333EA,
        0xFF0D9488, 0xFF64748B, 0xFFDB2777, 0xFF78716C, 0xFFCA8A04, 0xFF0891B2,
        0xFF65A30D, 0xFFE11D48, 0xFF7C3AED, 0xFF0F766E, 0xFFEA580C, 0xFF1E3A8A,
    )

    /** Icons you can pick from. */
    val ICONS: List<String> = listOf(
        "🛒", "🍔", "☕", "🍕", "🛵", "🍰", "🚕", "🚌", "🚇", "⛽", "🚗", "🅿️",
        "🔧", "🏠", "💡", "💧", "🔥", "🌐", "📅", "📱", "📞", "🏦", "💳", "💸",
        "👨‍👩‍👧", "👶", "🎁", "❤️", "💊", "🏥", "🎓", "📚", "👕", "💇", "🏋️", "⚽",
        "🎬", "🎮", "✈️", "🏖️", "🐾", "🧾", "🛠️", "🧴", "🧹", "💼", "🕌", "📦",
        "🍎", "🥖", "🥩", "🧃", "🍦", "🍽️", "🚿", "📶", "🏷️",
    )

    /** Starting category name -> (icon, colour). */
    val STARTER: List<Pair<String, Pair<String, Long>>> = listOf(
        "Groceries" to ("🛒" to 0xFF16A34A),
        "Eating out" to ("🍔" to 0xFFF97316),
        "Transport" to ("🚕" to 0xFF2563EB),
        "Fuel" to ("⛽" to 0xFFDC2626),
        "Home & bills" to ("🏠" to 0xFF4F46E5),
        "Installments" to ("📅" to 0xFF9333EA),
        "Phone lines" to ("📱" to 0xFF0D9488),
        "Bank fees" to ("🏦" to 0xFF64748B),
        "Family" to ("👨‍👩‍👧" to 0xFFDB2777),
        "Other" to ("📦" to 0xFF78716C),
    )

    /** Main category -> starter subcategories (name, icon). */
    val STARTER_SUBS: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Groceries" to listOf("Supermarket" to "🛒", "Fruit & veg" to "🍎", "Bakery" to "🥖", "Butcher" to "🥩"),
        "Eating out" to listOf("Restaurants" to "🍽️", "Coffee" to "☕", "Delivery" to "🛵", "Sweets" to "🍰"),
        "Transport" to listOf("Uber & taxi" to "🚕", "Metro & bus" to "🚇", "Parking" to "🅿️"),
        "Fuel" to listOf("Petrol" to "⛽", "Car service" to "🔧", "Car wash" to "🚿"),
        "Home & bills" to listOf("Electricity" to "💡", "Water" to "💧", "Gas" to "🔥", "Internet" to "🌐", "Rent" to "🏠"),
        "Phone lines" to listOf("Recharge" to "📱", "Mobile data" to "📶"),
        "Bank fees" to listOf("Transfer fees" to "💸", "Card fees" to "💳"),
        "Family" to listOf("Gifts" to "🎁", "Kids" to "👶"),
    )

    /** A colour for a new category: the first palette colour not used yet. */
    fun nextColor(used: Collection<Long>): Long = PALETTE.firstOrNull { it !in used } ?: PALETTE[used.size % PALETTE.size]
}
