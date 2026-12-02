package app.coinpulse.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Token
import app.coinpulse.data.model.Venue
import app.coinpulse.domain.AlertKind
import app.coinpulse.domain.PriceAlert
import app.coinpulse.domain.Repeat

@Entity(tableName = "tokens")
data class TokenEntity(
    @PrimaryKey val symbol: String,
    val name: String,
    val venue: Venue,
    val pinned: Boolean,
    val cmcId: Int?,
    val logoUrl: String?,
    /** Order on the watchlist. */
    val position: Int
)

fun TokenEntity.toModel() = Token(symbol, name, venue, pinned, cmcId, logoUrl)

fun Token.toEntity(position: Int) = TokenEntity(symbol, name, venue, pinned, cmcId, logoUrl, position)

@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val kind: AlertKind,
    val target: Double,
    val windowMinutes: Int,
    val repeat: Repeat,
    val enabled: Boolean,
    val armed: Boolean,
    val createdAt: Long,
    val lastFiredAt: Long?,
    val firedCount: Int
)

fun AlertEntity.toModel() =
    PriceAlert(id, symbol, kind, target, windowMinutes, repeat, enabled, armed, createdAt, lastFiredAt, firedCount)

fun PriceAlert.toEntity() =
    AlertEntity(id, symbol, kind, target, windowMinutes, repeat, enabled, armed, createdAt, lastFiredAt, firedCount)

@Entity(tableName = "quotes")
data class QuoteEntity(
    @PrimaryKey val symbol: String,
    val price: Double,
    val change24h: Double,
    val updatedAt: Long
)

fun QuoteEntity.toModel() = Quote(symbol, price, change24h, updatedAt)

fun Quote.toEntity() = QuoteEntity(symbol, price, change24h, updatedAt)
