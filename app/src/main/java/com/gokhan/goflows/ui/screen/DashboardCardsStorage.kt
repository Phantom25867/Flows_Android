package com.gokhan.goflows.ui.screen

/**
 * Genel bakış kartlarının sırası, genişliği ve görünürlüğü kullanıcının tercihlerinde saklanır;
 * yalnızca ekran durumunda tutulduğunda uygulama kapanınca düzen varsayılana dönüyordu.
 *
 * Biçim: `id:genis:gorunur` kayıtları `;` ile ayrılır (ör. `budget:1:1;savings:0:1`).
 * Kimlik olarak enum adı değil [DashboardCardType.id] kullanılır; sürümler arasında değişmez.
 */
internal const val DASHBOARD_CARDS_KEY = "dashboard_cards"

internal fun encodeDashboardCards(cards: List<DashboardCardItem>): String =
    cards.joinToString(";") { card ->
        "${card.type.id}:${if (card.isExpanded) 1 else 0}:${if (card.isVisible) 1 else 0}"
    }

/**
 * Kayıtlı düzeni okur. Bilinmeyen ya da tekrarlanan kartlar atlanır; sonradan eklenmiş kartlar
 * varsayılan ayarlarıyla sona eklenir. Kayıt yoksa ya da hiç okunamıyorsa null döner.
 */
internal fun decodeDashboardCards(raw: String?): List<DashboardCardItem>? {
    if (raw.isNullOrBlank()) return null
    val byId = DashboardCardType.entries.associateBy { it.id }
    val seen = mutableSetOf<DashboardCardType>()
    val cards = raw.split(';').mapNotNull { entry ->
        val parts = entry.split(':')
        if (parts.size != 3) return@mapNotNull null
        val type = byId[parts[0]] ?: return@mapNotNull null
        if (!seen.add(type)) return@mapNotNull null
        DashboardCardItem(type, isExpanded = parts[1] == "1", isVisible = parts[2] == "1")
    }
    if (cards.isEmpty()) return null
    return cards + DashboardCardType.entries.filterNot { it in seen }.map { DashboardCardItem(it) }
}
