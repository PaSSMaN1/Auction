package com.example.auction

import android.app.Application
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditVm(app: Application) : AndroidViewModel(app) {
    private val a = app as AuctionApp
    val existing = MutableLiveData<Lot?>()
    var image: String? = null
    val error = MutableLiveData<String>()
    val saved = MutableLiveData<Boolean>()

    fun load(id: Long) {
        if (existing.value != null) return
        viewModelScope.launch {
            val l = a.repo.lotOnce(id)
            existing.value = l
            if (image == null) image = l?.image
        }
    }

    fun save(title: String, desc: String, priceText: String, minutes: Int) {
        val err = Validators.text(title, "Название") ?: Validators.text(desc, "Описание") ?: Validators.price(priceText)
        if (err != null) { error.value = err; return }
        val p = priceText.replace(',', '.').toDouble()
        viewModelScope.launch {
            val old = existing.value
            val bids = if (old != null) a.repo.bidCount(old.id) else 0
            if (old != null && bids > 0 && p != old.startPrice) {
                error.value = "Нельзя менять стартовую цену лота со ставками"
                return@launch
            }
            val l = old?.copy(
                title = title.trim(),
                description = desc.trim(),
                startPrice = p,
                price = if (bids > 0) old.price else p,
                image = image
            ) ?: Lot(
                title = title.trim(),
                description = desc.trim(),
                startPrice = p,
                price = p,
                endTime = System.currentTimeMillis() + minutes * 60_000L,
                sellerId = a.session.userId,
                sellerLogin = a.session.login,
                image = image
            )
            a.repo.save(l)
            saved.value = true
        }
    }
}

class EditActivity : AppCompatActivity() {
    private val vm: EditVm by viewModels()

    private val gallery = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) save { Images.fromUri(this, uri) }
    }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp != null) save { Images.save(this, bmp) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)

        val minutes = findViewById<Spinner>(R.id.spTime)
        minutes.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item,
            listOf("1 минута", "5 минут", "1 час", "1 сутки"))

        val id = intent.getLongExtra("id", 0)
        if (id > 0) {
            vm.load(id)
            findViewById<TextView>(R.id.tvTime).visibility = View.GONE
            minutes.visibility = View.GONE
        }

        vm.existing.observe(this) { l ->
            if (l != null && savedInstanceState == null) {
                findViewById<TextInputEditText>(R.id.etTitle).setText(l.title)
                findViewById<TextInputEditText>(R.id.etDesc).setText(l.description)
                findViewById<TextInputEditText>(R.id.etPrice).setText(l.startPrice.toInt().toString())
            }
            preview()
        }
        preview()

        findViewById<Button>(R.id.btnGallery).setOnClickListener {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        findViewById<Button>(R.id.btnCamera).setOnClickListener { camera.launch(null) }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            vm.save(
                findViewById<TextInputEditText>(R.id.etTitle).text.toString(),
                findViewById<TextInputEditText>(R.id.etDesc).text.toString(),
                findViewById<TextInputEditText>(R.id.etPrice).text.toString(),
                intArrayOf(1, 5, 60, 1440)[minutes.selectedItemPosition]
            )
        }

        vm.error.observe(this) { toast(it) }
        vm.saved.observe(this) { toast("Лот сохранён"); finish() }
    }

    private fun save(block: () -> String?) {
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) { block() }
            if (path != null) { vm.image = path; preview() } else toast("Не удалось загрузить фото")
        }
    }

    private fun preview() {
        val iv = findViewById<ImageView>(R.id.ivPhoto)
        val b = Images.load(vm.image, 1024)
        if (b != null) {
            iv.colorFilter = null
            iv.setImageBitmap(b)
        } else {
            val res = Images.res(vm.image)
            iv.setImageResource(if (res != 0) res else R.drawable.ic_image)
            iv.setColorFilter(ContextCompat.getColor(this, if (res != 0) R.color.accent else R.color.muted))
        }
    }
}