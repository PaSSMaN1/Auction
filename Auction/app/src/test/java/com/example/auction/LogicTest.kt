package com.example.auction

import org.junit.Assert.*
import org.junit.Test

/** Юнит-тесты валидации, правил аукциона, поиска, фильтра и сортировки. */

class ValidatorsTest {
    @Test fun loginEmpty() = assertNotNull(Validators.login(""))
    @Test fun emailOk() = assertNull(Validators.email("user@mail.ru"))
    @Test fun emailBad() = assertNotNull(Validators.email("user@@mail"))
    @Test fun passShort() = assertNotNull(Validators.pass("123"))
    @Test fun passOk() = assertNull(Validators.pass("123456"))
    @Test fun priceComma() = assertNull(Validators.price("1500,50"))
    @Test fun priceZero() = assertNotNull(Validators.price("0"))
}

class RulesTest {
    private val now = 1_000_000L
    private fun lot(seller: Long = 2, end: Long = now + 10_000, sold: Boolean = false, winner: Long = 0) =
        Lot(id = 1, title = "t", description = "d", startPrice = 1000.0, price = 1000.0,
            endTime = end, sellerId = seller, sellerLogin = "s", winnerId = winner, sold = sold)

    @Test fun goodBid() = assertNull(Rules.bid(1100.0, lot(), 1, now))
    @Test fun smallStep() = assertNotNull(Rules.bid(1050.0, lot(), 1, now))
    @Test fun ownLot() = assertNotNull(Rules.bid(5000.0, lot(seller = 1), 1, now))
    @Test fun guest() = assertNotNull(Rules.bid(5000.0, lot(), 0, now))
    @Test fun ended() = assertNotNull(Rules.bid(5000.0, lot(end = now - 1), 1, now))
    @Test fun sold() = assertNotNull(Rules.bid(5000.0, lot(sold = true), 1, now))
    @Test fun winnerCanBuy() = assertTrue(Rules.canBuy(lot(end = now - 1, winner = 1), 1, now))
    @Test fun loserCannotBuy() = assertFalse(Rules.canBuy(lot(end = now - 1, winner = 2), 1, now))
    @Test fun activeNotBuyable() = assertFalse(Rules.canBuy(lot(winner = 1), 1, now))
    @Test fun finishBySeller() = assertTrue(Rules.canFinish(lot(seller = 1), 1, now))
    @Test fun finishByOther() = assertFalse(Rules.canFinish(lot(seller = 2), 1, now))
}

class FilterSortTest {
    private val now = 1_000_000L
    private fun lot(id: Long, t: String, p: Double, end: Long, seller: Long = 1, winner: Long = 0,
                    cart: Boolean = false, sold: Boolean = false) =
        Lot(id = id, title = t, description = "описание", startPrice = p, price = p, endTime = end,
            sellerId = seller, sellerLogin = "s", winnerId = winner, inCart = cart, sold = sold)

    private val list = listOf(
        lot(1, "Ваза", 300.0, now + 3000),
        lot(2, "Монета", 100.0, now + 1000, seller = 2),
        lot(3, "Часы", 200.0, now - 1, seller = 2, winner = 1),
        lot(4, "Картина", 500.0, now - 1, seller = 2, winner = 1, cart = true)
    )

    private val priceList = listOf(
        lot(1, "Дешёвый", 500.0, now + 1000),
        lot(2, "Средний", 5000.0, now + 1000),
        lot(3, "Дорогой", 15000.0, now + 1000)
    )

    @Test fun activeOnly() = assertEquals(2, FilterSort.apply(list, "", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now).size)
    @Test fun my() = assertEquals(1, FilterSort.apply(list, "", FilterSort.Tab.MY, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now).size)
    @Test fun won() = assertEquals(2, FilterSort.apply(list, "", FilterSort.Tab.WON, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now).size)
    @Test fun cart() = assertEquals(1, FilterSort.apply(list, "", FilterSort.Tab.CART, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now).size)
    @Test fun search() = assertEquals("Ваза", FilterSort.apply(list, "ваз", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now)[0].title)
    @Test fun priceUp() = assertEquals(listOf(100.0, 300.0),
        FilterSort.apply(list, "", FilterSort.Tab.LOTS, FilterSort.Sort.PRICE_UP, FilterSort.PriceFilter.ALL, 1, now).map { it.price })

    @Test fun filterUnder1k() = assertEquals(1,
        FilterSort.apply(priceList, "", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.UNDER_1K, 1, now).size)
    @Test fun filterBetween() = assertEquals(1,
        FilterSort.apply(priceList, "", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.BETWEEN_1K_10K, 1, now).size)
    @Test fun filterOver10k() = assertEquals(1,
        FilterSort.apply(priceList, "", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.OVER_10K, 1, now).size)
    @Test fun filterAll() = assertEquals(3,
        FilterSort.apply(priceList, "", FilterSort.Tab.LOTS, FilterSort.Sort.END, FilterSort.PriceFilter.ALL, 1, now).size)
}