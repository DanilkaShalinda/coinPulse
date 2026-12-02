package app.coinpulse.ui.watchlist

import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.CatalogEntry

/** Search rules shared with the macOS app: match symbol or name prefix, exact symbol first, then by volume. */
object SearchRanking {
    const val DEFAULT_LIMIT = 8

    fun rank(
        query: String,
        catalog: Map<String, CatalogEntry>,
        assets: Map<String, AssetInfo>,
        owned: Set<String>,
        limit: Int = DEFAULT_LIMIT
    ): List<String> {
        val q = query.trim().uppercase()
        if (q.isEmpty()) return emptyList()
        return catalog.keys
            .filter { s -> s !in owned && (s.startsWith(q) || assets[s]?.name?.uppercase()?.startsWith(q) == true) }
            .sortedWith(compareByDescending<String> { it == q }.thenByDescending { catalog[it]?.volume ?: 0.0 })
            .take(limit)
    }
}
