package com.example.auction

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Чистая логика: хэш пароля, валидация, правила аукциона, поиск/сортировка, форматирование. */

object Hash {
    fun of(login: String, pass: String): String =
        MessageDigest.getInstance("SHA-256").digest(("auction:$login:$pass").toByteArray())
            .joinToString("") { "%02x".format(it) }
}

object Validators {
    fun login(v: String) = if (v.isBlank()) "Введите логин" else null
    fun email(v: String) = if (Regex("^[\\w.+-]+@[\\w-]+\\.[A-Za-z]{2,}$").matches(v.trim())) null else "Некорректный email"
    fun pass(v: String) = if (v.length >= 6) null else "Пароль: минимум 6 символов"
    fun text(v: String, field: String) = if (v.isBlank()) "Заполните поле «$field»" else null
    fun price(v: String): String? {
        val p = v.replace(',', '.').toDoubleOrNull()
        return if (p == null || p <= 0) "Цена должна быть числом больше 0" else null
    }
}

object Rules {
    const val STEP = 100.0

    fun bid(amount: Double?, l: Lot, userId: Long, now: Long): String? = when {
        userId <= 0 -> "Войдите, чтобы делать ставки"
        amount == null || amount <= 0 -> "Введите сумму ставки"
        l.sold -> "Лот уже куплен"
        l.endTime <= now -> "Аукцион завершён"
        l.sellerId == userId -> "Нельзя ставить на свой лот"
        amount < l.price + STEP -> "Минимальная ставка ${Fmt.money(l.price + STEP)}"
        else -> null
    }

    fun canBuy(l: Lot, userId: Long, now: Long) =
        userId > 0 && !l.sold && l.endTime <= now && l.winnerId == userId

    fun canFinish(l: Lot, userId: Long, now: Long) =
        !l.sold && l.endTime > now && l.sellerId == userId
}

object FilterSort {
    enum class Tab { LOTS, MY, WON, CART }
    enum class Sort(val title: String) { END("Скоро конец"), PRICE_UP("Цена ↑"), PRICE_DOWN("Цена ↓"), NAME("По названию") }
    enum class PriceFilter(val title: String) {
        ALL("Все цены"),
        UNDER_1K("До 1 000 ₽"),
        BETWEEN_1K_10K("1 000 – 10 000 ₽"),
        OVER_10K("От 10 000 ₽")
    }

    fun apply(
        list: List<Lot>,
        q: String,
        tab: Tab,
        sort: Sort,
        priceFilter: PriceFilter,
        userId: Long,
        now: Long
    ): List<Lot> {
        var r = when (tab) {
            Tab.LOTS -> list.filter { !it.sold && it.endTime > now }
            Tab.MY -> list.filter { it.sellerId == userId && userId > 0 }
            Tab.WON -> list.filter { Rules.canBuy(it, userId, now) }
            Tab.CART -> list.filter { it.inCart && it.winnerId == userId && !it.sold }
        }
        if (q.isNotBlank()) {
            val s = q.trim().lowercase(Locale.getDefault())
            r = r.filter {
                it.title.lowercase(Locale.getDefault()).contains(s) ||
                        it.description.lowercase(Locale.getDefault()).contains(s)
            }
        }
        r = when (priceFilter) {
            PriceFilter.ALL -> r
            PriceFilter.UNDER_1K -> r.filter { it.price < 1000.0 }
            PriceFilter.BETWEEN_1K_10K -> r.filter { it.price in 1000.0..10000.0 }
            PriceFilter.OVER_10K -> r.filter { it.price > 10000.0 }
        }
        return when (sort) {
            Sort.END -> r.sortedBy { it.endTime }
            Sort.PRICE_UP -> r.sortedBy { it.price }
            Sort.PRICE_DOWN -> r.sortedByDescending { it.price }
            Sort.NAME -> r.sortedBy { it.title.lowercase(Locale.getDefault()) }
        }
    }
}

object Fmt {
    fun money(v: Double) = String.format(Locale("ru"), "%,.0f ₽", v)
    fun date(ts: Long) = SimpleDateFormat("dd.MM HH:mm", Locale("ru")).format(Date(ts))
    fun state(l: Lot, now: Long) = when {
        l.sold -> "Продан"
        l.endTime <= now -> "Завершён"
        else -> "Активен"
    }
}