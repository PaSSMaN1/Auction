package com.example.auction

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.room.*

/** Слой данных: сущности, DAO и база Room. */

@Entity(tableName = "users")
data class User(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val login: String,
    val email: String = "",
    val passHash: String = "",
    val role: String = "USER"
)

@Entity(tableName = "lots")
data class Lot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val startPrice: Double,
    val price: Double,
    val endTime: Long,
    val sellerId: Long,
    val sellerLogin: String,
    val winnerId: Long = 0,
    val winnerLogin: String = "",
    val image: String? = null,
    val inCart: Boolean = false,
    val sold: Boolean = false
)

@Entity(tableName = "bids")
data class Bid(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lotId: Long,
    val userId: Long,
    val userLogin: String,
    val amount: Double,
    val time: Long = System.currentTimeMillis()
)

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE login = :login LIMIT 1") suspend fun byLogin(login: String): User?
    @Query("SELECT * FROM users WHERE id = :id") suspend fun byId(id: Long): User?
    @Query("SELECT COUNT(*) FROM users") suspend fun count(): Int
    @Insert suspend fun insert(u: User): Long
    @Query("UPDATE users SET passHash = :hash WHERE id = :id") suspend fun setPass(id: Long, hash: String)
}

@Dao
interface LotDao {
    @Query("SELECT * FROM lots ORDER BY id DESC") fun all(): LiveData<List<Lot>>
    @Query("SELECT * FROM lots") suspend fun allOnce(): List<Lot>
    @Query("SELECT * FROM lots WHERE id = :id") fun observe(id: Long): LiveData<Lot?>
    @Query("SELECT * FROM lots WHERE id = :id") suspend fun byId(id: Long): Lot?
    @Query("SELECT * FROM lots WHERE winnerId = :uid AND inCart = 1 AND sold = 0") suspend fun cart(uid: Long): List<Lot>
    @Insert suspend fun insert(l: Lot): Long
    @Update suspend fun update(l: Lot)
    @Delete suspend fun delete(l: Lot)
    @Query("SELECT * FROM bids WHERE lotId = :id ORDER BY amount DESC") fun bids(id: Long): LiveData<List<Bid>>
    @Insert suspend fun insertBid(b: Bid)
    @Query("SELECT COUNT(*) FROM bids WHERE lotId = :id") suspend fun bidCount(id: Long): Int
    @Query("DELETE FROM bids WHERE lotId = :id") suspend fun deleteBids(id: Long)
}

@Database(entities = [User::class, Lot::class, Bid::class], version = 2, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun users(): UserDao
    abstract fun lots(): LotDao

    companion object {
        @Volatile private var i: Db? = null
        fun get(c: Context): Db = i ?: synchronized(this) {
            i ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "auction.db")
                .fallbackToDestructiveMigration()
                .build().also { i = it }
        }
    }
}