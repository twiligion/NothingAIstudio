package com.example

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import androidx.webkit.URLUtilCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DownloadHelper {
  private const val TAG = "AIStudioDownload"
  private val INVALID_FILENAME_CHARS = Regex("[/\\\\:*?\"<>|]")
  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  fun downloadDirectUrl(
    context: Context,
    url: String,
    contentDisposition: String?,
    mimetype: String?
  ) {
    val appContext = context.applicationContext
    try {
      val source = Uri.parse(url)
      val scheme = source.scheme?.lowercase(Locale.ROOT)
      if (scheme != "http" && scheme != "https") {
        if (scheme == "data") {
          saveDataUrl(appContext, url, mimetype)
          return
        }
        showToast(appContext, appContext.getString(R.string.download_failed))
        return
      }

      val request = DownloadManager.Request(source).apply {
        CookieManager.getInstance().getCookie(url)?.let { cookies ->
          addRequestHeader("Cookie", cookies)
        }
        addRequestHeader("Accept", "*/*")
        addRequestHeader("Referer", url)
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
      }

      val dispFilename = contentDisposition?.let {
        runCatching { URLUtilCompat.getFilenameFromContentDisposition(it) }.getOrNull()
      }
      val guessedFilename = URLUtil.guessFileName(url, contentDisposition, mimetype)
      val rawFilename = when {
        !dispFilename.isNullOrBlank() -> dispFilename
        !guessedFilename.isNullOrBlank() -> guessedFilename
        else -> "AIStudio_download_${System.currentTimeMillis()}"
      }
      val filename = sanitizeFilename(rawFilename, mimetype)

      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
      val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
      if (dm == null) {
        showToast(appContext, appContext.getString(R.string.download_failed))
        return
      }
      dm.enqueue(request)
      showToast(appContext, "${appContext.getString(R.string.download)}\n$filename")
    } catch (e: Exception) {
      if (BuildConfig.DEBUG) Log.e(TAG, "Download failed", e)
      showToast(appContext, appContext.getString(R.string.download_failed))
    }
  }

  fun downloadBlob(
    webView: WebView,
    url: String,
    suggestedFilename: String?,
    suggestedMimetype: String?
  ) {
    val jsObject = AIStudioConfig.DOWNLOAD_JS_OBJECT
    val cleanName = JSONObject.quote(suggestedFilename.orEmpty())
    val cleanType = JSONObject.quote(suggestedMimetype.orEmpty())
    val cleanUrl = JSONObject.quote(url)

    val js = """
      (function(){
        fetch($cleanUrl)
          .then(function(r){ return r.blob(); })
          .then(function(b){
            var fr = new FileReader();
            fr.onload = function(){
              var info = {
                name: $cleanName,
                type: b.type || $cleanType,
                data: fr.result
              };
              if (window.$jsObject && window.$jsObject.postMessage) {
                window.$jsObject.postMessage(JSON.stringify(info));
              }
            };
            fr.readAsDataURL(b);
          })
          .catch(function(){});
      })();
    """.trimIndent()

    webView.evaluateJavascript(js, null)
  }

  fun saveBlobJson(
    context: Context,
    jsonString: String
  ) {
    val appContext = context.applicationContext
    ioScope.launch {
      val result = runCatching {
        val blob = JSONObject(jsonString)
        if (blob.has("error")) throw IOException(blob.getString("error"))
        val mimetype = blob.optString("type").ifBlank { null }
        val data = blob.getString("data")
        val commaIdx = data.indexOf(',')
        val base64Data = if (commaIdx != -1) data.substring(commaIdx + 1) else data
        val bytes = Base64.decode(base64Data, Base64.DEFAULT)
        val filename = sanitizeFilename(blob.optString("name"), mimetype)
        saveBytes(appContext, bytes, filename, mimetype)
      }

      withContext(Dispatchers.Main) {
        result.onSuccess { savedName ->
          showToast(appContext, "${appContext.getString(R.string.download_saved)}\n$savedName")
        }.onFailure { err ->
          if (BuildConfig.DEBUG) Log.e(TAG, "Error saving blob data", err)
          showToast(appContext, appContext.getString(R.string.download_failed))
        }
      }
    }
  }

  private fun saveDataUrl(context: Context, dataUrl: String, fallbackMime: String?) {
    ioScope.launch {
      val result = runCatching {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx == -1) throw IOException("Malformed data URL")
        val header = dataUrl.substring(5, commaIdx)
        val isBase64 = header.endsWith(";base64", ignoreCase = true)
        val parsedMime = header.substringBefore(';').ifBlank { fallbackMime }
        val payload = dataUrl.substring(commaIdx + 1)
        val bytes = if (isBase64) {
          Base64.decode(payload, Base64.DEFAULT)
        } else {
          Uri.decode(payload).toByteArray(Charsets.UTF_8)
        }
        val filename = sanitizeFilename(null, parsedMime)
        saveBytes(context, bytes, filename, parsedMime)
      }

      withContext(Dispatchers.Main) {
        result.onSuccess { savedName ->
          showToast(context, "${context.getString(R.string.download_saved)}\n$savedName")
        }.onFailure { err ->
          if (BuildConfig.DEBUG) Log.e(TAG, "Error saving data URL", err)
          showToast(context, context.getString(R.string.download_failed))
        }
      }
    }
  }

  private fun saveBytes(
    context: Context,
    bytes: ByteArray,
    filename: String,
    mimetype: String?
  ): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      saveToMediaStore(context, bytes, filename, mimetype)
    } else {
      saveToDownloadsFolder(context, bytes, filename, mimetype)
    }
  }

  private fun sanitizeFilename(rawName: String?, mimetype: String?): String {
    var name = rawName.orEmpty().replace(INVALID_FILENAME_CHARS, "_").trim()
    if (name.isBlank() || name.startsWith(".")) {
      val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
      name = "AIStudio_$timestamp"
    }
    if (!mimetype.isNullOrBlank() && !name.contains('.')) {
      val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimetype)
      if (!ext.isNullOrBlank()) {
        name = "$name.$ext"
      }
    }
    return name
  }

  private fun saveToMediaStore(
    context: Context,
    bytes: ByteArray,
    filename: String,
    mimetype: String?
  ): String {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME, filename)
      put(
        MediaStore.Downloads.MIME_TYPE,
        if (mimetype.isNullOrBlank()) "application/octet-stream" else mimetype
      )
      put(MediaStore.Downloads.IS_PENDING, 1)
    }

    val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val item = resolver.insert(collection, values)
      ?: throw IOException("MediaStore insert returned null for $filename")

    try {
      resolver.openOutputStream(item)?.use { out ->
        out.write(bytes)
      } ?: throw IOException("Could not open output stream for $item")

      values.clear()
      values.put(MediaStore.Downloads.IS_PENDING, 0)
      resolver.update(item, values, null, null)
      return filename
    } catch (e: Exception) {
      // Remove orphan pending row so failed downloads do not pollute MediaStore
      runCatching { resolver.delete(item, null, null) }
      throw e
    }
  }

  private fun saveToDownloadsFolder(
    context: Context,
    bytes: ByteArray,
    filename: String,
    mimetype: String?
  ): String {
    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    if (!dir.isDirectory && !dir.mkdirs()) {
      throw IOException("Could not create download folder: ${dir.absolutePath}")
    }
    val dot = filename.lastIndexOf('.')
    val base = if (dot > 0) filename.substring(0, dot) else filename
    val ext = if (dot > 0) filename.substring(dot) else ""

    var file = File(dir, filename)
    var counter = 1
    while (file.exists()) {
      file = File(dir, "$base ($counter)$ext")
      counter++
    }

    FileOutputStream(file).use { out ->
      out.write(bytes)
    }

    MediaScannerConnection.scanFile(
      context,
      arrayOf(file.absolutePath),
      if (mimetype.isNullOrBlank()) null else arrayOf(mimetype),
      null
    )
    return file.name
  }

  private fun showToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
  }
}
