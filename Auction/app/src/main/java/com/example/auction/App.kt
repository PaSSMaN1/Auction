package com.example.auction

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import kotlinx.coroutines.runBlocking

/** Сессия и настройки в SharedPreferences. */
class Session(c: Context) {
    private val p = c.getSharedPreferences("app", Context.MODE_PRIVATE)

    val userId: Long get() = p.getLong("id", 0)
    val login: String get() = p.getString("login", "") ?: ""
    val isAdmin: Boolean get() = p.getString("role", "") == "ADMIN"
    val isGuest: Boolean get() = p.getBoolean("guest", false)
    val isLogged: Boolean get() = isGuest || userId > 0

    fun enter(u: User) {
        p.edit().putLong("id", u.id).putString("login", u.login).putString("role", u.role).putBoolean("guest", false).apply()
    }

    fun guest() { p.edit().clear().putBoolean("guest", true).apply() }
    fun exit() { p.edit().clear().apply() }

    var theme: Int
        get() = p.getInt("theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        set(v) { p.edit().putInt("theme", v).apply() }

    var notifyOn: Boolean
        get() = p.getBoolean("notify", true)
        set(v) { p.edit().putBoolean("notify", v).apply() }

    var usd: Double
        get() = p.getFloat("usd", 0f).toDouble()
        set(v) { p.edit().putFloat("usd", v.toFloat()).apply() }
}

/** Точка сборки зависимостей и стартовые данные. */
class AuctionApp : Application() {
    lateinit var session: Session
    lateinit var repo: Repo

    override fun onCreate() {
        super.onCreate()
        session = Session(this)
        val db = Db.get(this)
        repo = Repo(db, session)
        AppCompatDelegate.setDefaultNightMode(session.theme)
        runBlocking { seed(db) }
    }

    private suspend fun seed(db: Db) {
        if (db.users().count() > 0) return
        val u1 = db.users().insert(User(login = "1", email = "1@auction.ru", passHash = Hash.of("1", "123456")))
        val u2 = db.users().insert(User(login = "2", email = "2@auction.ru", passHash = Hash.of("2", "123456")))
        db.users().insert(User(login = "3", email = "3@auction.ru", passHash = Hash.of("3", "123456"), role = "ADMIN"))
        val now = System.currentTimeMillis()
        val min = 60_000L

        db.lots().insert(Lot(title = "Старинная ваза", description = "Фарфор, XIX век, идеальное состояние.",
            startPrice = 1000.0, price = 1000.0, endTime = now + 60 * min, sellerId = u1, sellerLogin = "1", image = "res:vase"))
        db.lots().insert(Lot(title = "Ретро-фотоаппарат", description = "Плёночный, рабочий, с чехлом.",
            startPrice = 500.0, price = 500.0, endTime = now + 5 * min, sellerId = u1, sellerLogin = "1", image = "res:camera"))
        val won1 = db.lots().insert(Lot(title = "Коллекционная монета", description = "Серебро 925, 1899 год.",
            startPrice = 1200.0, price = 1500.0, endTime = now - min, sellerId = u1, sellerLogin = "1",
            winnerId = u2, winnerLogin = "2", image = "res:coin"))
        db.lots().insertBid(Bid(lotId = won1, userId = u2, userLogin = "2", amount = 1500.0))
        db.lots().insert(Lot(title = "Наручные часы", description = "Механика, Швейцария, требуют ТО.",
            startPrice = 22000.0, price = 22000.0, endTime = now + 1440 * min, sellerId = u1, sellerLogin = "1", image = "res:watch"))
        db.lots().insert(Lot(title = "Картина «Закат»", description = "Холст, масло, 2020 год.",
            startPrice = 45000.0, price = 45000.0, endTime = now + 2880 * min, sellerId = u1, sellerLogin = "1", image = "res:painting"))

        db.lots().insert(Lot(title = "Фарфоровая статуэтка", description = "Фарфор, ручная роспись, 1960 год.",
            startPrice = 800.0, price = 800.0, endTime = now + 30 * min, sellerId = u2, sellerLogin = "2", image = "res:vase"))
        db.lots().insert(Lot(title = "Плёночный объектив", description = "50 мм, светосильный, байонет М42.",
            startPrice = 1200.0, price = 1200.0, endTime = now + 10 * min, sellerId = u2, sellerLogin = "2", image = "res:camera"))
        val won2 = db.lots().insert(Lot(title = "Серебряный рубль", description = "Серебро 900, 1924 год, сохран.",
            startPrice = 1500.0, price = 2000.0, endTime = now - min, sellerId = u2, sellerLogin = "2",
            winnerId = u1, winnerLogin = "1", image = "res:coin"))
        db.lots().insertBid(Bid(lotId = won2, userId = u1, userLogin = "1", amount = 2000.0))
        db.lots().insert(Lot(title = "Карманные часы", description = "Латунь, механика, начало XX века.",
            startPrice = 5000.0, price = 5000.0, endTime = now + 4320 * min, sellerId = u2, sellerLogin = "2", image = "res:watch"))
        db.lots().insert(Lot(title = "Акварель «Утро»", description = "Бумага, акварель, 2018 год.",
            startPrice = 3000.0, price = 3000.0, endTime = now + 2880 * min, sellerId = u2, sellerLogin = "2", image = "res:painting"))
    }
}