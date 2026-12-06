package com.example.auction

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit

class DetailVm(app: Application) : AndroidViewModel(app) {
    private val a = app as AuctionApp
    private val id = MutableLiveData<Long>()
    val lot: LiveData<Lot?> = id.switchMap { a.repo.lot(it) }
    val bids: LiveData<List<Bid>> = id.switchMap { a.repo.bids(it) }
    val usd = MutableLiveData<Double?>()
    val msg = MutableLiveData<String>()
    val deleted = MutableLiveData<Boolean>()

    fun load(lotId: Long) {
        if (id.value == lotId) return
        id.value = lotId
        viewModelScope.launch { usd.value = a.repo.usd() }
    }

    fun bid(text: String) {
        val l = lot.value ?: return
        viewModelScope.launch {
            a.repo.bid(l.id, text.replace(',', '.').toDoubleOrNull())
                .onSuccess { msg.value = "Ставка принята"; remind(l) }
                .onFailure { msg.value = it.message ?: "Ошибка" }
        }
    }

    private fun remind(l: Lot) {
        val delay = l.endTime - System.currentTimeMillis()
        if (delay <= 0 || !a.session.notifyOn) return
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("title" to l.title)).build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork("lot_${l.id}", ExistingWorkPolicy.REPLACE, req)
    }

    fun finish() {
        val l = lot.value ?: return
        viewModelScope.launch {
            a.repo.finish(l.id).onSuccess { msg.value = "Аукцион завершён" }
                .onFailure { msg.value = it.message ?: "Ошибка" }
        }
    }

    fun cart(add: Boolean) {
        val l = lot.value ?: return
        viewModelScope.launch {
            a.repo.toCart(l.id, add).onSuccess { msg.value = if (add) "Добавлено в корзину" else "Убрано из корзины" }
                .onFailure { msg.value = it.message ?: "Ошибка" }
        }
    }

    fun remove() {
        val l = lot.value ?: return
        viewModelScope.launch {
            a.repo.delete(l.id).onSuccess { deleted.value = true }
                .onFailure { msg.value = it.message ?: "Ошибка" }
        }
    }
}

class DetailActivity : AppCompatActivity() {
    private val vm: DetailVm by viewModels()
    private val session by lazy { (application as AuctionApp).session }

    private val perm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)
        val lotId = intent.getLongExtra("id", 0)
        vm.load(lotId)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            perm.launch(Manifest.permission.POST_NOTIFICATIONS)

        val photo = findViewById<ImageView>(R.id.ivPhoto)
        val history = findViewById<LinearLayout>(R.id.bids)
        val bidBox = findViewById<View>(R.id.boxBid)
        val btnBid = findViewById<Button>(R.id.btnBid)
        val btnFinish = findViewById<Button>(R.id.btnFinish)
        val btnCart = findViewById<Button>(R.id.btnCart)
        val btnEdit = findViewById<Button>(R.id.btnEdit)
        val btnDelete = findViewById<Button>(R.id.btnDelete)
        val guestHint = findViewById<TextView>(R.id.tvGuest)

        vm.lot.observe(this) { l ->
            if (l == null) { finish(); return@observe }
            val now = System.currentTimeMillis()
            val ended = l.endTime <= now
            val mine = session.userId == l.sellerId && session.userId > 0
            val winner = Rules.canBuy(l, session.userId, now)

            findViewById<TextView>(R.id.tvTitle).text = l.title
            findViewById<TextView>(R.id.tvPrice).text = Fmt.money(l.price)
            findViewById<TextView>(R.id.tvDesc).text = l.description
            var info = "${Fmt.state(l, now)} · продавец ${l.sellerLogin}\nОкончание: ${Fmt.date(l.endTime)}"
            if (l.winnerLogin.isNotEmpty()) info += "\nЛидер: ${l.winnerLogin}"
            if (l.sold) info += "\nКуплен пользователем ${l.winnerLogin}"
            findViewById<TextView>(R.id.tvInfo).text = info

            val b = Images.load(l.image, 1024)
            if (b != null) {
                photo.colorFilter = null
                photo.setImageBitmap(b)
            } else {
                val res = Images.res(l.image)
                photo.setImageResource(if (res != 0) res else R.drawable.ic_image)
                photo.setColorFilter(ContextCompat.getColor(this, if (res != 0) R.color.accent else R.color.muted))
            }

            guestHint.visibility = if (session.isGuest) View.VISIBLE else View.GONE
            val canBid = !session.isGuest && !mine && !ended && !l.sold
            bidBox.visibility = if (canBid) View.VISIBLE else View.GONE
            btnBid.visibility = if (canBid) View.VISIBLE else View.GONE
            btnFinish.visibility = if (Rules.canFinish(l, session.userId, now)) View.VISIBLE else View.GONE
            btnCart.visibility = if (winner) View.VISIBLE else View.GONE
            btnCart.text = if (l.inCart) "Убрать из корзины" else "В корзину"
            btnEdit.visibility = if (mine && !l.sold) View.VISIBLE else View.GONE
            btnDelete.visibility = if (session.isAdmin) View.VISIBLE else View.GONE
        }

        vm.bids.observe(this) { list ->
            history.removeAllViews()
            if (list.isEmpty()) {
                val t = TextView(this); t.text = "Ставок пока нет"; history.addView(t)
            } else list.forEach {
                val t = TextView(this)
                t.text = "${it.userLogin} — ${Fmt.money(it.amount)} · ${Fmt.date(it.time)}"
                t.setPadding(0, 6, 0, 6)
                history.addView(t)
            }
        }

        vm.usd.observe(this) { r ->
            val v = findViewById<TextView>(R.id.tvUsd)
            val price = vm.lot.value?.price
            if (r != null && r > 0 && price != null) {
                v.visibility = View.VISIBLE
                v.text = String.format(Locale("ru"), "≈ $%,.0f по курсу ЦБ", price / r)
            } else v.visibility = View.GONE
        }

        btnBid.setOnClickListener { vm.bid(findViewById<TextInputEditText>(R.id.etBid).text.toString()) }
        btnFinish.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle("Завершить аукцион?")
                .setMessage("Победителем станет участник с максимальной ставкой")
                .setPositiveButton("Завершить") { _, _ -> vm.finish() }
                .setNegativeButton("Отмена", null).show()
        }
        btnCart.setOnClickListener { vm.cart(vm.lot.value?.inCart == false) }
        btnEdit.setOnClickListener { startActivity(Intent(this, EditActivity::class.java).putExtra("id", lotId)) }
        btnDelete.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle("Удалить лот?")
                .setMessage("Действие необратимо")
                .setPositiveButton("Удалить") { _, _ -> vm.remove() }
                .setNegativeButton("Отмена", null).show()
        }
        guestHint.setOnClickListener {
            session.exit()
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
        }

        vm.msg.observe(this) { toast(it) }
        vm.deleted.observe(this) { toast("Лот удалён"); finish() }
    }
}