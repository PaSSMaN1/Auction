package com.example.auction

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

fun Context.toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

fun AppCompatActivity.needUser(s: Session, action: () -> Unit) {
    if (!s.isGuest) { action(); return }
    MaterialAlertDialogBuilder(this).setTitle("Нужен аккаунт")
        .setMessage("Гость может только смотреть лоты. Войдите или зарегистрируйтесь.")
        .setPositiveButton("Войти") { _, _ ->
            s.exit()
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
        }
        .setNegativeButton("Отмена", null).show()
}

object Images {
    fun fromUri(c: Context, uri: Uri): String? = try {
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.let { save(c, it) }
    } catch (e: Exception) { null }

    fun save(c: Context, b: Bitmap): String? = try {
        val f = File(File(c.filesDir, "img").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        f.absolutePath
    } catch (e: Exception) { null }

    fun load(path: String?, max: Int): Bitmap? {
        if (path == null || path.startsWith("res:")) return null
        return try {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, o)
            var s = 1
            while (maxOf(o.outWidth, o.outHeight) / s > max) s *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
        } catch (e: Exception) { null }
    }

    fun res(path: String?): Int = when (path) {
        "res:vase" -> R.drawable.photo_vase
        "res:camera" -> R.drawable.photo_camera
        "res:coin" -> R.drawable.photo_coin
        "res:watch" -> R.drawable.photo_watch
        "res:painting" -> R.drawable.photo_painting
        else -> 0
    }
}

object Notify {
    fun show(c: Context, title: String, text: String) {
        if (!Session(c).notifyOn) return
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel("auction", "Аукцион", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify((System.currentTimeMillis() % 10000).toInt(),
            NotificationCompat.Builder(c, "auction").setSmallIcon(R.drawable.ic_star)
                .setContentTitle(title).setContentText(text).setAutoCancel(true).build())
    }
}

class ReminderWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        Notify.show(applicationContext, "Аукцион завершён", "Лот «${inputData.getString("title")}» — проверьте результат")
        return Result.success()
    }
}

object Csv {
    fun build(lots: List<Lot>): String = buildString {
        append("Название;Цена;Статус;Продавец;Победитель\n")
        lots.forEach {
            append("${it.title};${it.price};${Fmt.state(it, System.currentTimeMillis())};${it.sellerLogin};${it.winnerLogin}\n")
        }
    }

    fun write(c: Context, uri: Uri, text: String): Boolean = try {
        c.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }; true
    } catch (e: Exception) { false }
}