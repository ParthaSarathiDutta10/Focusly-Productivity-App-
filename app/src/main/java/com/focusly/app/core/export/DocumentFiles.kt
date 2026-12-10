package com.focusly.app.core.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** SAF URIs are selected by ActivityResultContracts, never broad storage access. */
object DocumentFiles {
  suspend fun write(context: Context, uri: Uri, block: suspend (OutputStream) -> Unit) = withContext(Dispatchers.IO) {
    require(uri.scheme == "content") { "Select a document destination." }
    context.contentResolver.openOutputStream(uri, "wt")?.use { block(it) }
      ?: error("This destination could not be opened for writing.")
  }

  suspend fun <T> read(context: Context, uri: Uri, block: (InputStream) -> T): T = withContext(Dispatchers.IO) {
    require(uri.scheme == "content") { "Select a backup document." }
    context.contentResolver.openInputStream(uri)?.use(block)
      ?: error("This document could not be opened.")
  }

  fun open(context: Context, uri: Uri, mimeType: String): Boolean = runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
  }.isSuccess

  fun share(context: Context, uri: Uri, mimeType: String) {
    val send = Intent(Intent.ACTION_SEND).setType(mimeType).putExtra(Intent.EXTRA_STREAM, uri)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share export"))
  }

  fun cachedUri(context: Context, file: File): Uri {
    require(file.canonicalPath.startsWith(File(context.cacheDir, "exports").canonicalPath + File.separator))
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
  }
}
