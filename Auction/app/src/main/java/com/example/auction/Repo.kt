package com.example.auction

import androidx.room.withTransaction
import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET

/** Внешний API курсов ЦБ РФ. */
data class Rates(@SerializedName("Valute") val valute: Map<String, Rate>?)
data class Rate(@SerializedName("Value") val value: Double, @SerializedName("Nominal") val nominal: Int)

interface CbrApi {
    @GET("daily_json.js") suspend fun rates(): Rates
}

/** Репозиторий: единая точка доступа к данным для ViewModel. */
class Repo(private val db: Db, private val s: Session) {

    private val api: CbrApi by lazy {
        Retrofit.Builder().baseUrl("https://www.cbr-xml-daily.ru/")
            .addConverterFactory(GsonConverterFactory.create()).build().create(CbrApi::class.java)
    }

    suspend fun login(login: String, pass: String): Result<User> = runCatching {
        val u = db.users().byLogin(login.trim()) ?: error("Пользователь не найден")
        check(u.passHash == Hash.of(u.login, pass)) { "Неверный пароль" }
        u
    }

    suspend fun register(login: String, email: String, pass: String): Result<User> = runCatching {
        val l = login.trim()
        check(db.users().byLogin(l) == null) { "Логин уже занят" }
        val u = User(login = l, email = email.trim(), passHash = Hash.of(l, pass))
        u.copy(id = db.users().insert(u))
    }

    suspend fun reset(login: String, email: String, pass: String): Result<Unit> = runCatching {
        val u = db.users().byLogin(login.trim()) ?: error("Пользователь не найден")
        check(u.email.equals(email.trim(), true)) { "Email не совпадает" }
        db.users().setPass(u.id, Hash.of(u.login, pass))
    }

    suspend fun user(id: Long) = db.users().byId(id)

    fun lots() = db.lots().all()
    fun lot(id: Long) = db.lots().observe(id)
    fun bids(id: Long) = db.lots().bids(id)
    suspend fun lotOnce(id: Long) = db.lots().byId(id)
    suspend fun allLots() = db.lots().allOnce()
    suspend fun bidCount(id: Long) = db.lots().bidCount(id)
    suspend fun save(l: Lot) { if (l.id > 0) db.lots().update(l) else db.lots().insert(l) }

    suspend fun bid(lotId: Long, amount: Double?): Result<Unit> = runCatching {
        val l = db.lots().byId(lotId) ?: error("Лот не найден")
        val err = Rules.bid(amount, l, s.userId, System.currentTimeMillis())
        check(err == null) { err!! }
        db.withTransaction {
            db.lots().insertBid(Bid(lotId = lotId, userId = s.userId, userLogin = s.login, amount = amount!!))
            db.lots().update(l.copy(price = amount, winnerId = s.userId, winnerLogin = s.login))
        }
    }

    suspend fun finish(lotId: Long): Result<Unit> = runCatching {
        val l = db.lots().byId(lotId) ?: error("Лот не найден")
        check(Rules.canFinish(l, s.userId, System.currentTimeMillis())) { "Завершить может только продавец активного лота" }
        db.lots().update(l.copy(endTime = System.currentTimeMillis()))
    }

    suspend fun toCart(lotId: Long, add: Boolean): Result<Unit> = runCatching {
        val l = db.lots().byId(lotId) ?: error("Лот не найден")
        check(Rules.canBuy(l, s.userId, System.currentTimeMillis())) { "В корзину можно добавить только выигранный лот" }
        db.lots().update(l.copy(inCart = add))
    }

    suspend fun checkout(): Result<Double> = runCatching {
        val items = db.lots().cart(s.userId)
        check(items.isNotEmpty()) { "Корзина пуста" }
        db.withTransaction { items.forEach { db.lots().update(it.copy(sold = true, inCart = false)) } }
        items.sumOf { it.price }
    }

    suspend fun delete(lotId: Long): Result<Unit> = runCatching {
        check(s.isAdmin) { "Удалять лоты может только админ" }
        val l = db.lots().byId(lotId) ?: error("Лот не найден")
        db.withTransaction { db.lots().deleteBids(l.id); db.lots().delete(l) }
    }

    suspend fun usd(): Double? = try {
        val r = api.rates().valute?.get("USD") ?: error("нет данных")
        (r.value / r.nominal).also { s.usd = it }
    } catch (e: Exception) { s.usd.takeIf { it > 0 } }
}