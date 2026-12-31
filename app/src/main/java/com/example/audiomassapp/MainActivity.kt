package com.example.audiomassapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermissionRequest: PermissionRequest? = null
    private val exportStreams = ConcurrentHashMap<String, OutputStream>()

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val results = if (uri != null) arrayOf(uri) else null
        filePathCallback?.onReceiveValue(results)
        filePathCallback = null
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        pendingPermissionRequest?.let { req ->
            if (isGranted) {
                req.grant(req.resources)
            } else {
                req.deny()
                Toast.makeText(this, "需要麦克风权限才能录音", Toast.LENGTH_SHORT).show()
            }
        }
        pendingPermissionRequest = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        setupWebView()
        setupBackNavigation()

        webView.loadUrl("https://appassets.androidplatform.net/assets/audiomass/index.html")
    }

    override fun onDestroy() {
        exportStreams.values.forEach { runCatching { it.close() } }
        exportStreams.clear()
        super.onDestroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
            useWideViewPort = true
            loadWithOverviewMode = true
        }

        webView.addJavascriptInterface(AndroidAudioBridge(), "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                fileChooserLauncher.launch(arrayOf("audio/*"))
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                if (request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) {
                    if (ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        request.grant(request.resources)
                    } else {
                        pendingPermissionRequest = request
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                } else {
                    request.deny()
                }
            }
        }

        webView.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            if (url != null && url.startsWith("blob:")) {
                val safeMime = mimeType?.takeIf { it.isNotBlank() } ?: "audio/mpeg"
                val guessedName = URLUtil.guessFileName(url, contentDisposition, safeMime)
                    .ifBlank { "audiomass_${System.currentTimeMillis()}.mp3" }
                val escapedName = guessedName.replace("\"", "_")

                val jsChunkedExport = """
                    (async function() {
                        const CHUNK_SIZE = 512 * 1024;
                        let sessionId = "";
                        try {
                            const res = await fetch("$url");
                            const blob = await res.blob();
                            sessionId = AndroidBridge.beginSave("$escapedName", "$safeMime");
                            if (!sessionId) throw new Error("无法创建写入流");

                            for (let offset = 0; offset < blob.size; offset += CHUNK_SIZE) {
                                const slice = blob.slice(offset, offset + CHUNK_SIZE);
                                const base64Chunk = await new Promise((resolve, reject) => {
                                    const reader = new FileReader();
                                    reader.onloadend = () => resolve(reader.result.split(',')[1]);
                                    reader.onerror = reject;
                                    reader.readAsDataURL(slice);
                                });
                                AndroidBridge.appendChunk(sessionId, base64Chunk);
                            }
                            AndroidBridge.finishSave(sessionId, "$escapedName");
                        } catch (err) {
                            if (sessionId) AndroidBridge.abortSave(sessionId);
                            AndroidBridge.onError(err.toString());
                        }
                    })();
                """.trimIndent()

                webView.evaluateJavascript(jsChunkedExport, null)
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    inner class AndroidAudioBridge {
        @JavascriptInterface
        fun beginSave(fileName: String, mimeType: String): String {
            return try {
                val stream: OutputStream = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                        put(
                            MediaStore.Audio.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_MUSIC}/AudioMass"
                        )
                    }
                    val uri = contentResolver.insert(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        values
                    ) ?: return ""
                    contentResolver.openOutputStream(uri) ?: return ""
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        "AudioMass"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    FileOutputStream(File(dir, fileName))
                }

                val sessionId = UUID.randomUUID().toString()
                exportStreams[sessionId] = BufferedOutputStream(stream, 64 * 1024)
                sessionId
            } catch (e: Exception) {
                onError(e.message ?: "初始化文件失败")
                ""
            }
        }

        @JavascriptInterface
        fun appendChunk(sessionId: String, base64Chunk: String) {
            val stream = exportStreams[sessionId] ?: return
            val bytes = Base64.decode(base64Chunk, Base64.DEFAULT)
            stream.write(bytes)
        }

        @JavascriptInterface
        fun finishSave(sessionId: String, fileName: String) {
            exportStreams.remove(sessionId)?.use { it.flush() }
            runOnUiThread {
                Toast.makeText(
                    this@MainActivity,
                    "已保存到 音乐/AudioMass/$fileName",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        @JavascriptInterface
        fun abortSave(sessionId: String) {
            exportStreams.remove(sessionId)?.let { runCatching { it.close() } }
        }

        @JavascriptInterface
        fun onError(message: String) {
            runOnUiThread {
                Toast.makeText(this@MainActivity, "导出失败: $message", Toast.LENGTH_LONG).show()
            }
        }
    }
}
