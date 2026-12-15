package com.example.vrjumpjump.p7a3c9e1b.game

import android.content.Context
import android.os.Environment
import java.io.File

sealed class ModelSource {
    data class AssetModel(val assetUri: String, val displayName: String) : ModelSource()
    data class LocalFileModel(val file: File, val displayName: String, val folderHint: String) : ModelSource()
}

/**
 * Scans accessible device directories and bundled assets for .glb / .gltf / .usdz models
 * so players can pick custom 3D pawns directly inside the VR SpatialUI without leaving Stage.
 */
object ModelFileScanner {

    private val SUPPORTED_EXTENSIONS = setOf("glb", "gltf", "usdz", "usd")

    /** Returns the app's dedicated models folder (always readable/writable on Android 15 without extra permissions). */
    fun ensureAppModelsDir(context: Context): File? {
        return runCatching {
            val dir = context.getExternalFilesDir("models")
            if (dir != null && !dir.exists()) {
                dir.mkdirs()
            }
            dir
        }.getOrNull()
    }

    fun scanAvailableModels(context: Context): List<ModelSource> {
        val results = mutableListOf<ModelSource>()
        val seenPaths = HashSet<String>()

        // 1. App-scoped models directory (zero permission required on Android 15)
        val appModelsDir = ensureAppModelsDir(context)
        if (appModelsDir != null) {
            scanDirectory(appModelsDir, "应用模型目录", results, seenPaths)
        }

        // 2. Public Download / Documents directories (gracefully skipped if scoped-storage blocks access)
        runCatching {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null) {
                scanDirectory(downloadDir, "Download", results, seenPaths)
            }
        }
        runCatching {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            if (docsDir != null) {
                scanDirectory(docsDir, "Documents", results, seenPaths)
            }
        }

        // 3. Bundled APK assets (.glb / .gltf / .usdz)
        runCatching {
            val assetList = context.assets.list("")?.toList().orEmpty()
            for (name in assetList) {
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in SUPPORTED_EXTENSIONS) {
                    results.add(ModelSource.AssetModel("asset://$name", "$name (内置模型)"))
                }
            }
        }

        return results
    }

    private fun scanDirectory(
        dir: File,
        folderHint: String,
        out: MutableList<ModelSource>,
        seenPaths: MutableSet<String>,
        depth: Int = 0,
    ) {
        if (depth > 2 || !dir.exists() || !dir.isDirectory) return
        val files = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (file in files) {
            if (file.isDirectory) {
                scanDirectory(file, folderHint, out, seenPaths, depth + 1)
            } else if (file.isFile) {
                val ext = file.extension.lowercase()
                if (ext in SUPPORTED_EXTENSIONS && seenPaths.add(file.absolutePath)) {
                    out.add(
                        ModelSource.LocalFileModel(
                            file = file,
                            displayName = file.name,
                            folderHint = folderHint,
                        )
                    )
                }
            }
        }
    }
}
