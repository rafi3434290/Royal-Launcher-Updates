package com.example.data.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import android.webkit.MimeTypeMap
import com.example.R
import java.io.File
import java.io.FileNotFoundException

/**
 * Exposes Royal Launcher's private instance, skin, and controlmap folders to the
 * native Android System Files app — mirroring PojavLauncher's LocalStorageProvider.
 */
class RoyalDocumentsProvider : DocumentsProvider() {

    companion object {
        const val ROOT_ID = "royal_launcher_root"
        fun authority(context: Context): String = "${context.packageName}.documents"

        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            DocumentsContract.Root.COLUMN_ROOT_ID,
            DocumentsContract.Root.COLUMN_MIME_TYPES,
            DocumentsContract.Root.COLUMN_FLAGS,
            DocumentsContract.Root.COLUMN_ICON,
            DocumentsContract.Root.COLUMN_TITLE,
            DocumentsContract.Root.COLUMN_SUMMARY,
            DocumentsContract.Root.COLUMN_DOCUMENT_ID,
            DocumentsContract.Root.COLUMN_AVAILABLE_BYTES,
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_FLAGS,
            DocumentsContract.Document.COLUMN_SIZE,
        )
    }

    private fun baseDir(): File = File(requireNotNull(context).filesDir, "").apply { mkdirs() }

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val root = baseDir()
        result.newRow().apply {
            add(DocumentsContract.Root.COLUMN_ROOT_ID, ROOT_ID)
            add(DocumentsContract.Root.COLUMN_DOCUMENT_ID, root.absolutePath)
            add(DocumentsContract.Root.COLUMN_TITLE, context?.getString(R.string.app_name) ?: "Royal Launcher")
            add(DocumentsContract.Root.COLUMN_SUMMARY, "Instances, Mods, Shaders, Skins & Controls")
            add(
                DocumentsContract.Root.COLUMN_FLAGS,
                DocumentsContract.Root.FLAG_LOCAL_ONLY or
                    DocumentsContract.Root.FLAG_SUPPORTS_CREATE or
                    DocumentsContract.Root.FLAG_SUPPORTS_IS_CHILD,
            )
            add(DocumentsContract.Root.COLUMN_ICON, R.mipmap.ic_launcher)
            add(DocumentsContract.Root.COLUMN_MIME_TYPES, "*/*")
            add(DocumentsContract.Root.COLUMN_AVAILABLE_BYTES, root.freeSpace)
        }
        return result
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        includeFile(result, resolveFile(documentId))
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val parent = resolveFile(parentDocumentId)
        val children = parent.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
        children.forEach { file -> includeFile(result, file) }
        return result
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        val parent = runCatching { resolveFile(parentDocumentId).canonicalPath }.getOrNull() ?: return false
        val child = runCatching { resolveFile(documentId).canonicalPath }.getOrNull() ?: return false
        return child.startsWith(parent)
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        val file = resolveFile(documentId)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val parent = resolveFile(parentDocumentId)
        val safeName = displayName.replace(Regex("[/\\\\]"), "_").ifBlank { "new_file" }
        var target = File(parent, safeName)
        var counter = 1
        while (target.exists()) {
            val dot = safeName.lastIndexOf('.')
            target = if (dot > 0) {
                File(parent, "${safeName.substring(0, dot)}_$counter${safeName.substring(dot)}")
            } else {
                File(parent, "${safeName}_$counter")
            }
            counter++
        }
        if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
            if (!target.mkdirs()) throw FileNotFoundException("Failed to create folder $safeName")
        } else {
            if (!target.createNewFile()) throw FileNotFoundException("Failed to create file $safeName")
        }
        return target.absolutePath
    }

    override fun deleteDocument(documentId: String) {
        val file = resolveFile(documentId)
        if (!file.deleteRecursively()) {
            throw FileNotFoundException("Failed to delete ${file.name}")
        }
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val file = resolveFile(documentId)
        val safeName = displayName.replace(Regex("[/\\\\]"), "_").ifBlank { file.name }
        val target = File(file.parentFile, safeName)
        if (!file.renameTo(target)) throw FileNotFoundException("Failed to rename ${file.name}")
        return target.absolutePath
    }

    private fun resolveFile(documentId: String): File {
        val baseCanonical = baseDir().canonicalPath
        val file = File(documentId)
        val canonical = file.canonicalPath
        if (!canonical.startsWith(baseCanonical) || !file.exists()) {
            throw FileNotFoundException("Document not accessible: $documentId")
        }
        return file
    }

    private fun includeFile(result: MatrixCursor, file: File) {
        var flags = DocumentsContract.Document.FLAG_SUPPORTS_DELETE or
            DocumentsContract.Document.FLAG_SUPPORTS_RENAME
        if (file.isDirectory) {
            flags = flags or DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE
        } else {
            flags = flags or DocumentsContract.Document.FLAG_SUPPORTS_WRITE
        }
        val mime = if (file.isDirectory) {
            DocumentsContract.Document.MIME_TYPE_DIR
        } else {
            val ext = file.extension.lowercase()
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        result.newRow().apply {
            add(DocumentsContract.Document.COLUMN_DOCUMENT_ID, file.absolutePath)
            add(DocumentsContract.Document.COLUMN_MIME_TYPE, mime)
            add(DocumentsContract.Document.COLUMN_DISPLAY_NAME, file.name)
            add(DocumentsContract.Document.COLUMN_LAST_MODIFIED, file.lastModified())
            add(DocumentsContract.Document.COLUMN_FLAGS, flags)
            add(DocumentsContract.Document.COLUMN_SIZE, if (file.isDirectory) 0L else file.length())
        }
    }
}

object SystemFilesLauncher {
    /**
     * Opens Royal Launcher's private folder directly inside Android's System Files app,
     * just like PojavLauncher's "Open Data Directory" button.
     */
    fun openInSystemFiles(context: Context, subFolder: File? = null): Boolean {
        val authority = RoyalDocumentsProvider.authority(context)
        val targetDoc = subFolder?.apply { mkdirs() } ?: context.filesDir
        val browseUri = DocumentsContract.buildDocumentUri(authority, targetDoc.absolutePath)
        val rootUri = DocumentsContract.buildRootUri(authority, RoyalDocumentsProvider.ROOT_ID)

        val candidates = listOf(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(browseUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            },
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, browseUri)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        return false
    }
}
