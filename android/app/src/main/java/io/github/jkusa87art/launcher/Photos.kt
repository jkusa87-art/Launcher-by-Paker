package io.github.jkusa87art.launcher

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

/** Własne zdjęcia z pamięci telewizora i pendrive'a, które widzi Android. */
object Photos {
    val permission: String get() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
    fun allowed(c: Context) = c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Telefon: zdjęcia wybrane w oknie Androida, skopiowane do programu. */
    fun own(c: Context): List<java.io.File> = java.io.File(c.filesDir, "own").listFiles()?.sortedBy { it.name }.orEmpty()

    fun list(c: Context): List<Uri> {
        if (!allowed(c)) return emptyList()
        val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val out = ArrayList<Uri>()
        c.contentResolver.query(base, arrayOf("_id", "width", "height"), "width >= 1200 AND width > height", null, "_id")?.use { q ->
            while (q.moveToNext() && out.size < 5000) out += ContentUris.withAppendedId(base, q.getLong(0))
        }
        return out
    }

    fun pick(c: Context, at: Int, max: Int): Bitmap? {
        val l = list(c); if (l.isEmpty()) return null
        val u = l[(at * 7919L).mod(l.size.toLong()).toInt()] // wymieszane, ale bez powtórek pod rząd
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, u)) { d, info, _ ->
            val k = info.size.width / max; if (k > 1) d.setTargetSampleSize(k)
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
        o.inSampleSize = maxOf(1, Integer.highestOneBit(maxOf(1, o.outWidth / max))); o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565
        return c.contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, o) }
    }
}
