package com.aethercontrol.layout

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Manages importing, persisting, listing, and deleting `.mlo` layouts
 * inside the app's internal storage (`filesDir/mlo_layouts/<id>/`).
 */
class MloRepository(private val context: Context) {

    private val layoutsRoot: File = File(context.filesDir, "mlo_layouts").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("aether_mlo_prefs", Context.MODE_PRIVATE)

    fun getSelectedLayoutId(): String? = prefs.getString("selected_layout_id", null)

    fun setSelectedLayoutId(id: String?) {
        prefs.edit().apply {
            if (id == null) remove("selected_layout_id")
            else putString("selected_layout_id", id)
        }.apply()
    }

    suspend fun listLayouts(): List<MloLayout> = withContext(Dispatchers.IO) {
        val dirs = layoutsRoot.listFiles()?.filter { it.isDirectory } ?: return@withContext emptyList()
        dirs.mapNotNull { dir ->
            val xmlFile = File(dir, "layout.xml")
            if (!xmlFile.isFile) return@mapNotNull null
            runCatching {
                xmlFile.inputStream().use { MloParser.parse(it, id = dir.name, directory = dir) }
            }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    suspend fun loadLayout(id: String): MloLayout? = withContext(Dispatchers.IO) {
        val dir = File(layoutsRoot, id)
        val xmlFile = File(dir, "layout.xml")
        if (!dir.isDirectory || !xmlFile.isFile) return@withContext null
        runCatching {
            xmlFile.inputStream().use { MloParser.parse(it, id = id, directory = dir) }
        }.getOrNull()
    }

    /**
     * Imports a `.mlo` archive from [uri], extracts it safely (blocking zip-slip paths),
     * validates `layout.xml`, and returns the parsed [MloLayout].
     */
    suspend fun importFromUri(uri: Uri): Result<MloLayout> = withContext(Dispatchers.IO) {
        val tempId = "layout_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val targetDir = File(layoutsRoot, tempId)
        try {
            targetDir.mkdirs()
            val canonicalRoot = targetDir.canonicalPath + File.separator

            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

            var extractedFiles = 0
            stream.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val entryName = entry.name.replace('\\', '/')
                        if (!entry.isDirectory && entryName.isNotBlank()) {
                            val outFile = File(targetDir, entryName)
                            if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                                zis.closeEntry()
                                entry = zis.nextEntry
                                continue
                            }
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                zis.copyTo(fos)
                            }
                            extractedFiles++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            if (extractedFiles == 0) {
                targetDir.deleteRecursively()
                return@withContext Result.failure(IllegalArgumentException("The selected file is not a valid .mlo (ZIP) layout archive."))
            }

            val xmlFile = File(targetDir, "layout.xml")
            if (!xmlFile.isFile) {
                // Some custom archives wrap contents in a single root folder
                val nested = targetDir.walkTopDown().firstOrNull { it.isFile && it.name.equals("layout.xml", ignoreCase = true) }
                if (nested == null) {
                    targetDir.deleteRecursively()
                    return@withContext Result.failure(IllegalArgumentException("No layout.xml found inside the .mlo file."))
                }
                val nestedParent = nested.parentFile ?: targetDir
                nestedParent.listFiles()?.forEach { child ->
                    val dest = File(targetDir, child.name)
                    if (child.canonicalPath != dest.canonicalPath) {
                        child.renameTo(dest)
                    }
                }
            }

            val finalXml = File(targetDir, "layout.xml")
            val parsed = finalXml.inputStream().use {
                MloParser.parse(it, id = tempId, directory = targetDir)
            }
            if (parsed.pages.isEmpty() || parsed.pages.all { it.controls.isEmpty() }) {
                targetDir.deleteRecursively()
                return@withContext Result.failure(IllegalArgumentException("This .mlo layout contains no controls."))
            }

            Result.success(parsed)
        } catch (e: Exception) {
            targetDir.deleteRecursively()
            Result.failure(e)
        }
    }

    suspend fun deleteLayout(id: String): Boolean = withContext(Dispatchers.IO) {
        val dir = File(layoutsRoot, id)
        if (!dir.exists()) return@withContext false
        if (getSelectedLayoutId() == id) setSelectedLayoutId(null)
        dir.deleteRecursively()
    }
}
