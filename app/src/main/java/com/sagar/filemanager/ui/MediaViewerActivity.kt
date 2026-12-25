package com.sagar.filemanager.ui

import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sagar.filemanager.core.FileKind
import com.sagar.filemanager.core.MagicDetector
import java.io.File

class MediaViewerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val path = intent.getStringExtra("path") ?: return finish()
        val file = File(path)
        if (!file.exists()) return finish()
        title = file.name

        when (MagicDetector.detect(file)) {
            FileKind.IMAGE -> showImage(file)
            FileKind.AUDIO, FileKind.VIDEO -> showMedia(file)
            FileKind.PDF -> showPdf(file)
            FileKind.FONT -> showFont(file)
            else -> finish()
        }
    }

    private fun showImage(file: File) {
        val iv = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            runCatching { setImageBitmap(BitmapFactory.decodeFile(file.absolutePath)) }
        }
        setContentView(iv)
    }

    private fun showMedia(file: File) {
        val playerView = PlayerView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        setContentView(playerView)
        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun showPdf(file: File) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val maxPages = renderer.pageCount.coerceAtMost(10)
                    for (i in 0 until maxPages) {
                        renderer.openPage(i).use { page ->
                            val bmp = android.graphics.Bitmap.createBitmap(
                                page.width * 2, page.height * 2, android.graphics.Bitmap.Config.ARGB_8888
                            )
                            page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            container.addView(ImageView(this).apply {
                                adjustViewBounds = true
                                setImageBitmap(bmp)
                                setPadding(0, 0, 0, 16)
                            })
                        }
                    }
                    if (renderer.pageCount > maxPages) {
                        container.addView(TextView(this).apply {
                            text = "Showing first $maxPages of ${renderer.pageCount} pages."
                        })
                    }
                }
            }
        }.onFailure {
            container.addView(TextView(this).apply { text = "Failed to open PDF: ${it.message}" })
        }
        setContentView(ScrollView(this).apply { addView(container) })
    }

    private fun showFont(file: File) {
        val tf = runCatching { Typeface.createFromFile(file) }.getOrNull()
        val tv = TextView(this).apply {
            setPadding(32, 32, 32, 32)
            textSize = 22f
            if (tf != null) typeface = tf
            text = "Font: ${file.name}\n\nABCDEFGHIJKLMNOPQRSTUVWXYZ\nabcdefghijklmnopqrstuvwxyz\n0123456789 !@#$%^&*()\n\nThe quick brown fox jumps over the lazy dog.\nनमस्ते दुनिया — सागर फ़ाइल मैनेजर"
        }
        setContentView(ScrollView(this).apply { addView(tv) })
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
