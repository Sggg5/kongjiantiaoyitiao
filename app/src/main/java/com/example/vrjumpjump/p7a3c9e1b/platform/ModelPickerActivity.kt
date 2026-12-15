package com.example.vrjumpjump.p7a3c9e1b.platform

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.vrjumpjump.p7a3c9e1b.game.ModelFileScanner
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Thread-safe handoff bridge between [ModelPickerActivity] and the Spatial Stage.
 */
object ModelImportBus {
    private val listenerRef = AtomicReference<((File?, String?) -> Unit)?>(null)
    private val pendingFileRef = AtomicReference<File?>(null)

    fun register(listener: (File?, String?) -> Unit) {
        listenerRef.set(listener)
        val pending = pendingFileRef.getAndSet(null)
        if (pending != null) {
            listener(pending, null)
        }
    }

    fun unregister() {
        listenerRef.set(null)
    }

    fun emitSuccess(file: File) {
        val listener = listenerRef.get()
        if (listener != null) {
            listener(file, null)
        } else {
            pendingFileRef.set(file)
        }
    }

    fun emitError(message: String) {
        listenerRef.get()?.invoke(null, message)
    }
}

/**
 * Lightweight translucent Activity launched from the Spatial Stage to open
 * PICO OS's system file manager (ACTION_OPEN_DOCUMENT), copy the chosen 3D model
 * into the app's persistent models folder, and return immediately to VR.
 */
class ModelPickerActivity : ComponentActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val openDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) {
                finish()
                return@registerForActivityResult
            }
            copyUriToModelsFolder(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            runCatching {
                openDocumentLauncher.launch(arrayOf("*/*"))
            }.onFailure { err ->
                ModelImportBus.emitError("无法打开系统文件管理器：${err.message ?: "未知错误"}")
                finish()
            }
        }
    }

    private fun copyUriToModelsFolder(uri: Uri) {
        ioExecutor.execute {
            runCatching {
                val rawName = resolveDisplayName(uri) ?: "imported_model.glb"
                val safeName = rawName.replace(Regex("[^a-zA-Z0-9._\\-\\u4e00-\\u9fa5]"), "_")
                val modelsDir = ModelFileScanner.ensureAppModelsDir(applicationContext)
                    ?: filesDir
                val outFile = File(modelsDir, safeName)
                contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                } ?: error("无法读取所选文件")
                outFile
            }.onSuccess { savedFile ->
                ModelImportBus.emitSuccess(savedFile)
            }.onFailure { err ->
                ModelImportBus.emitError("导入文件失败：${err.message ?: "无法读取"}")
            }
            runOnUiThread { finish() }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        fun launch(context: android.content.Context) {
            val intent = Intent(context, ModelPickerActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
