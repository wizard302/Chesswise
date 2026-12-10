package io.github.wizard302.chesswise.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.wizard302.chesswise.feature.analysis.DocumentTooLargeException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.Reader

/** Files larger than this are not read: a game or a few thousand of them are far smaller. */
const val MAX_DOCUMENT_BYTES = 32L * 1024 * 1024

/**
 * Opens a document the user picked or shared with the app, as text. Reading past
 * [MAX_DOCUMENT_BYTES] throws [DocumentTooLargeException]. Null if it cannot be opened.
 */
fun openDocumentReader(context: Context, uri: Uri): Reader? {
    val stream = try {
        context.contentResolver.openInputStream(uri)
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } ?: return null
    // PGN files from older programs are often Latin-1; their moves still read, names may not.
    return LimitedInputStream(stream, MAX_DOCUMENT_BYTES).reader(Charsets.UTF_8)
}

/** Writes [text] into a document the user chose to create. */
fun writeDocument(context: Context, uri: Uri, text: String) {
    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write $uri")
    stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

private class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
    private var count = 0L

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) counted(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = super.read(buffer, offset, length)
        if (read > 0) counted(read)
        return read
    }

    private fun counted(bytes: Int) {
        count += bytes
        if (count > limit) throw DocumentTooLargeException()
    }
}

/** The name the document goes by, such as "tactics.pgn"; null if the provider does not say. */
fun documentName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
} catch (_: SecurityException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
