package com.example.auction

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

/** ViewModel авторизации: вход, регистрация, сброс пароля, гость. */
class AuthVm(app: Application) : AndroidViewModel(app) {
    private val a = app as AuctionApp
    val error = MutableLiveData<String>()
    val ok = MutableLiveData<Boolean>()

    fun login(l: String, p: String) {
        if (l.isBlank() || p.isBlank()) { error.value = "Заполните логин и пароль"; return }
        viewModelScope.launch {
            a.repo.login(l, p).onSuccess { a.session.enter(it); ok.value = true }
                .onFailure { error.value = it.message ?: "Ошибка" }
        }
    }

    fun register(l: String, e: String, p: String, p2: String) {
        val err = check(l, e, p, p2)
        if (err != null) { error.value = err; return }
        viewModelScope.launch {
            a.repo.register(l, e, p).onSuccess { a.session.enter(it); ok.value = true }
                .onFailure { error.value = it.message ?: "Ошибка" }
        }
    }

    fun reset(l: String, e: String, p: String, p2: String) {
        val err = check(l, e, p, p2)
        if (err != null) { error.value = err; return }
        viewModelScope.launch {
            a.repo.reset(l, e, p).onSuccess { ok.value = true }
                .onFailure { error.value = it.message ?: "Ошибка" }
        }
    }

    private fun check(l: String, e: String, p: String, p2: String) =
        Validators.login(l) ?: Validators.email(e) ?: Validators.pass(p) ?: if (p != p2) "Пароли не совпадают" else null

    fun guest() { a.session.guest(); ok.value = true }
}

/** Один экран авторизации в трёх режимах: вход, регистрация, восстановление. */
class AuthActivity : AppCompatActivity() {
    private val vm: AuthVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = (application as AuctionApp).session
        if (s.isLogged) { go(); return }
        setContentView(R.layout.activity_auth)

        val mode = intent.getStringExtra("mode") ?: "login"
        val isLogin = mode == "login"
        val isRegister = mode == "register"

        val login = findViewById<TextInputEditText>(R.id.etLogin)
        val email = findViewById<TextInputEditText>(R.id.etEmail)
        val pass = findViewById<TextInputEditText>(R.id.etPassword)
        val pass2 = findViewById<TextInputEditText>(R.id.etPassword2)
        val action = findViewById<Button>(R.id.btnAction)
        val guest = findViewById<Button>(R.id.btnGuest)
        val reg = findViewById<TextView>(R.id.tvRegister)
        val forgot = findViewById<TextView>(R.id.tvForgot)
        val back = findViewById<TextView>(R.id.tvBack)

        findViewById<TextView>(R.id.tvTitle).text = when {
            isLogin -> "Аукцион"
            isRegister -> "Регистрация"
            else -> "Новый пароль"
        }
        findViewById<TextView>(R.id.tvHint).text = when {
            isLogin -> "Демо: 1, 2 — участники, 3 — админ. Пароль: 123456"
            isRegister -> "Создайте аккаунт участника"
            else -> "Укажите логин и email из регистрации"
        }
        findViewById<View>(R.id.boxEmail).visibility = if (isLogin) View.GONE else View.VISIBLE
        findViewById<View>(R.id.boxPassword2).visibility = if (isLogin) View.GONE else View.VISIBLE
        guest.visibility = if (isLogin) View.VISIBLE else View.GONE
        reg.visibility = if (isLogin) View.VISIBLE else View.GONE
        forgot.visibility = if (isLogin) View.VISIBLE else View.GONE
        back.visibility = if (isLogin) View.GONE else View.VISIBLE
        action.text = when { isLogin -> "Войти"; isRegister -> "Создать аккаунт"; else -> "Сменить пароль" }

        action.setOnClickListener {
            val l = login.text.toString()
            val e = email.text.toString()
            val p = pass.text.toString()
            val p2 = pass2.text.toString()
            when {
                isLogin -> vm.login(l, p)
                isRegister -> vm.register(l, e, p, p2)
                else -> vm.reset(l, e, p, p2)
            }
        }
        guest.setOnClickListener { vm.guest() }
        reg.setOnClickListener { open("register") }
        forgot.setOnClickListener { open("reset") }
        back.setOnClickListener { finish() }

        vm.error.observe(this) { toast(it) }
        vm.ok.observe(this) {
            if (mode == "reset") { toast("Пароль изменён, войдите с новым паролем"); finish() }
            else go()
        }
    }

    private fun open(mode: String) {
        startActivity(Intent(this, AuthActivity::class.java).putExtra("mode", mode))
    }

    private fun go() {
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}