// Lens GX6 — minimal read-only FileProvider (no AndroidX dependency).
// Serves the full-quality original file to the app the user shares to.
// Only files under this app's own external-files / files / cache folders
// can ever be served, and only read-only.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException

class GxFileProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? {
        val ext = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "jpg", "jpeg" -> "image/jpeg"
                "mp4" -> "video/mp4"
                else -> "application/octet-stream"
            }
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor {
        val file = resolve(uri)
        val cols = projection?.toList()
            ?: listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols.toTypedArray())
        val row = cols.map { col ->
            when (col) {
                OpenableColumns.DISPLAY_NAME -> file.name
                OpenableColumns.SIZE -> file.length()
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    @Throws(FileNotFoundException::class)
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode.contains("w")) throw FileNotFoundException("Lens GX6 shares are read-only")
        val file = resolve(uri)
        if (!file.isFile) throw FileNotFoundException(file.name)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    /** Map content://…/files/<relative path> back to a file, refusing escapes. */
    private fun resolve(uri: Uri): File {
        val ctx = context ?: throw FileNotFoundException("no context")
        val segments = uri.pathSegments
        if (segments.isEmpty() || segments[0] != "files") throw FileNotFoundException(uri.toString())
        val relative = segments.drop(1).joinToString("/")
        for (root in roots(ctx)) {
            val candidate = File(root, relative).canonicalFile
            val rootCanon = root.canonicalFile
            if (candidate.path.startsWith(rootCanon.path + File.separator) && candidate.exists()) {
                return candidate
            }
        }
        throw FileNotFoundException(uri.toString())
    }

    companion object {
        const val AUTHORITY = "com.geniusx6.gx6cam.fileprovider"

        private fun roots(ctx: Context): List<File> = listOfNotNull(
            ctx.getExternalFilesDir(null), ctx.filesDir, ctx.cacheDir
        )

        /** content:// Uri for a file under one of the app folders, or null. */
        fun uriFor(ctx: Context, file: File): Uri? {
            val canon = file.canonicalFile
            for (root in roots(ctx)) {
                val rootCanon = root.canonicalFile
                if (canon.path.startsWith(rootCanon.path + File.separator)) {
                    val relative = canon.path.removePrefix(rootCanon.path + File.separator)
                    val builder = Uri.Builder().scheme("content").authority(AUTHORITY)
                        .appendPath("files")
                    relative.split(File.separator).forEach { builder.appendPath(it) }
                    return builder.build()
                }
            }
            return null
        }
    }
}
