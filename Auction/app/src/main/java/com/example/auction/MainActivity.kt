package com.example.auction

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.launch

/** ViewModel списка: вкладки, поиск, фильтр по цене, сортировка, корзина. */
class MainVm(app: Application) : AndroidViewModel(app) {
    private val a = app as AuctionApp
    private val src = a.repo.lots()
    private var q = ""
    private var order = FilterSort.Sort.END
    private var priceFilter = FilterSort.PriceFilter.ALL
    private var tab = FilterSort.Tab.LOTS

    val lots = MediatorLiveData<List<Lot>>()
    val msg = MutableLiveData<String>()
    val ordered = MutableLiveData<Double>()

    init { lots.addSource(src) { apply() }; apply() }

    private fun apply() {
        lots.value = FilterSort.apply(
            src.value ?: emptyList(), q, tab, order, priceFilter, a.session.userId, System.currentTimeMillis()
        )
    }

    fun setQuery(v: String) { q = v; apply() }
    fun setSort(v: FilterSort.Sort) { order = v; apply() }
    fun setFilter(v: FilterSort.PriceFilter) { priceFilter = v; apply() }
    fun setTab(v: FilterSort.Tab) { tab = v; apply() }
    fun tab() = tab
    fun sortTitle() = order.title
    fun filterActive() = priceFilter != FilterSort.PriceFilter.ALL

    fun toCart(l: Lot, add: Boolean) {
        viewModelScope.launch { a.repo.toCart(l.id, add).onFailure { msg.value = it.message ?: "Ошибка" } }
    }

    fun checkout() {
        viewModelScope.launch {
            a.repo.checkout()
                .onSuccess { ordered.value = it; Notify.show(getApplication(), "Заказ оформлен", "Сумма: ${Fmt.money(it)}") }
                .onFailure { msg.value = it.message ?: "Ошибка" }
        }
    }

    fun clearMsg() { msg.value = "" }
    fun clearOrder() { ordered.value = 0.0 }
}

/** Адаптер карточек лотов. */
class LotAdapter(private val open: (Lot) -> Unit) : RecyclerView.Adapter<LotAdapter.H>() {
    private var items = emptyList<Lot>()
    var action: ((Lot) -> Unit)? = null
    var actionTitle = ""

    fun submit(l: List<Lot>) { items = l; notifyDataSetChanged() }

    class H(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.ivLot)
        val title: TextView = v.findViewById(R.id.tvTitle)
        val sub: TextView = v.findViewById(R.id.tvSub)
        val price: TextView = v.findViewById(R.id.tvPrice)
        val btn: Button = v.findViewById(R.id.btnAction)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        H(LayoutInflater.from(p.context).inflate(R.layout.item_lot, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: H, i: Int) {
        val l = items[i]
        val now = System.currentTimeMillis()
        h.title.text = l.title
        h.sub.text = "${Fmt.state(l, now)} · продавец ${l.sellerLogin} · до ${Fmt.date(l.endTime)}"
        h.price.text = Fmt.money(l.price)
        val b = Images.load(l.image, 256)
        if (b != null) {
            h.img.colorFilter = null
            h.img.setImageBitmap(b)
        } else {
            val res = Images.res(l.image)
            h.img.setImageResource(if (res != 0) res else R.drawable.ic_image)
            h.img.setColorFilter(ContextCompat.getColor(h.itemView.context, if (res != 0) R.color.accent else R.color.muted))
        }
        h.btn.visibility = if (action == null) View.GONE else View.VISIBLE
        h.btn.text = actionTitle
        h.btn.setOnClickListener { action?.invoke(l) }
        h.itemView.setOnClickListener { open(l) }
    }
}

/** Главный экран: список лотов, вкладки, поиск, фильтр, сортировка, корзина. */
class MainActivity : AppCompatActivity() {
    private val vm: MainVm by viewModels()
    private val session by lazy { (application as AuctionApp).session }
    private lateinit var adapter: LotAdapter
    private lateinit var empty: TextView
    private lateinit var bar: View
    private lateinit var total: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!session.isLogged) { startActivity(Intent(this, AuthActivity::class.java)); finish(); return }
        setContentView(R.layout.activity_main)

        adapter = LotAdapter { startActivity(Intent(this, DetailActivity::class.java).putExtra("id", it.id)) }
        val rec = findViewById<RecyclerView>(R.id.recycler)
        rec.layoutManager = LinearLayoutManager(this)
        rec.adapter = adapter
        empty = findViewById(R.id.tvEmpty)
        bar = findViewById(R.id.cartBar)
        total = findViewById(R.id.tvTotal)
        findViewById<Button>(R.id.btnCheckout).setOnClickListener { vm.checkout() }

        vm.lots.observe(this) { render(it) }
        vm.msg.observe(this) { if (it.isNotBlank()) { toast(it); vm.clearMsg() } }
        vm.ordered.observe(this) { sum ->
            if (sum > 0) {
                MaterialAlertDialogBuilder(this).setTitle("Заказ оформлен")
                    .setMessage("Лоты выкуплены на сумму ${Fmt.money(sum)}. Оплата учебная, деньги не списываются.")
                    .setPositiveButton("Ок", null).show()
                vm.clearOrder()
            }
        }

        findViewById<EditText>(R.id.etSearch).doAfterTextChanged { vm.setQuery(it?.toString() ?: "") }

        val filter = findViewById<Button>(R.id.btnFilter)
        filter.text = if (vm.filterActive()) "Фильтр ✓" else "Фильтр"
        filter.setOnClickListener { v ->
            val p = PopupMenu(this, v)
            FilterSort.PriceFilter.values().forEach { p.menu.add(0, it.ordinal, it.ordinal, it.title) }
            p.setOnMenuItemClickListener {
                vm.setFilter(FilterSort.PriceFilter.values()[it.itemId])
                filter.text = if (vm.filterActive()) "Фильтр ✓" else "Фильтр"
                true
            }
            p.show()
        }

        val sort = findViewById<Button>(R.id.btnSort)
        sort.text = vm.sortTitle()
        sort.setOnClickListener { v ->
            val p = PopupMenu(this, v)
            FilterSort.Sort.values().forEach { p.menu.add(0, it.ordinal, it.ordinal, it.title) }
            p.setOnMenuItemClickListener { vm.setSort(FilterSort.Sort.values()[it.itemId]); sort.text = vm.sortTitle(); true }
            p.show()
        }

        val nav = findViewById<BottomNavigationView>(R.id.nav)
        nav.setOnItemSelectedListener {
            vm.setTab(tabOf(it.itemId))
            findViewById<TextView>(R.id.tvTitle).text = titleOf(it.itemId)
            true
        }
        val start = savedInstanceState?.getInt("tab") ?: R.id.nav_lots
        nav.selectedItemId = start
        vm.setTab(tabOf(start))
        findViewById<TextView>(R.id.tvTitle).text = titleOf(start)

        findViewById<ImageButton>(R.id.btnProfile).setOnClickListener { startActivity(Intent(this, ProfileActivity::class.java)) }
        findViewById<FloatingActionButton>(R.id.fab).setOnClickListener {
            needUser(session) { startActivity(Intent(this, EditActivity::class.java)) }
        }
    }

    private fun render(list: List<Lot>) {
        val tab = vm.tab()
        val add: (Lot) -> Unit = { vm.toCart(it, true) }
        val remove: (Lot) -> Unit = { vm.toCart(it, false) }
        adapter.action = when (tab) {
            FilterSort.Tab.WON -> add
            FilterSort.Tab.CART -> remove
            else -> null
        }
        adapter.actionTitle = if (tab == FilterSort.Tab.WON) "В корзину" else "Убрать"
        adapter.submit(list)
        empty.text = when {
            session.isGuest && tab != FilterSort.Tab.LOTS -> "Раздел доступен после входа"
            tab == FilterSort.Tab.CART -> "Корзина пуста"
            tab == FilterSort.Tab.WON -> "Пока нет выигранных лотов"
            tab == FilterSort.Tab.MY -> "Вы ещё не выложили лот"
            else -> "Ничего не найдено"
        }
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        bar.visibility = if (tab == FilterSort.Tab.CART) View.VISIBLE else View.GONE
        total.text = "Итого: " + Fmt.money(list.sumOf { it.price })
    }

    private fun tabOf(id: Int) = when (id) {
        R.id.nav_my -> FilterSort.Tab.MY
        R.id.nav_won -> FilterSort.Tab.WON
        R.id.nav_cart -> FilterSort.Tab.CART
        else -> FilterSort.Tab.LOTS
    }

    private fun titleOf(id: Int) = when (id) {
        R.id.nav_my -> "Мои лоты"
        R.id.nav_won -> "Выигрыши"
        R.id.nav_cart -> "Корзина"
        else -> "Аукцион"
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (session.isLogged) out.putInt("tab", findViewById<BottomNavigationView>(R.id.nav).selectedItemId)
    }
}