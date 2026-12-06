package com.example.auction

import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileVm(app: Application) : AndroidViewModel(app) {
    private val a = app as AuctionApp
    val user = MutableLiveData<User?>()
    val ready = MutableLiveData<String>()
    val msg = MutableLiveData<String>()
    private var last = ""

    init { viewModelScope.launch { user.value = if (a.session.userId > 0) a.repo.user(a.session.userId) else null } }

    fun export() { viewModelScope.launch { last = Csv.build(a.repo.allLots()); ready.value = last } }

    fun write(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { Csv.write(getApplication(), uri, last) }
            msg.value = if (ok) "Файл сохранён" else "Ошибка записи"
        }
    }
}

class ProfileActivity : AppCompatActivity() {
    private val vm: ProfileVm by viewModels()
    private val session by lazy { (application as AuctionApp).session }

    private val file = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.write(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        vm.user.observe(this) { u ->
            findViewById<TextView>(R.id.tvLogin).text = u?.login ?: "Гость"
            findViewById<TextView>(R.id.tvRole).text = when (u?.role) {
                "ADMIN" -> "Администратор: может удалять любые лоты"
                "USER" -> "Участник: лоты, ставки, корзина"
                else -> "Гость: только просмотр"
            }
        }

        val theme = findViewById<MaterialSwitch>(R.id.swTheme)
        theme.isChecked = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        theme.setOnCheckedChangeListener { _, on ->
            session.theme = if (on) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            AppCompatDelegate.setDefaultNightMode(session.theme)
        }

        val notify = findViewById<MaterialSwitch>(R.id.swNotify)
        notify.isChecked = session.notifyOn
        notify.setOnCheckedChangeListener { _, on -> session.notifyOn = on }

        findViewById<Button>(R.id.btnExport).setOnClickListener { vm.export() }
        vm.ready.observe(this) { file.launch("auction.csv") }
        vm.msg.observe(this) { toast(it) }

        findViewById<Button>(R.id.btnExit).setOnClickListener {
            session.exit()
            startActivity(Intent(this, AuthActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }
}