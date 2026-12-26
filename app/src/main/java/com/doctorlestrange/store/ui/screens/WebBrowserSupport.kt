package com.doctorlestrange.store.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.JavascriptInterface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Locale

private const val MAX_BLOB_DOWNLOAD_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

internal sealed class JsDialogRequest {
    abstract val message: String
    protected var resolved = false
    abstract fun cancel()

    data class Alert(
        override val message: String,
        private val onConfirm: () -> Unit,
        private val onCancel: () -> Unit
    ) : JsDialogRequest() {
        fun confirm() {
            if (resolved) return
            resolved = true
            onConfirm()
        }
        override fun cancel() {
            if (resolved) return
            resolved = true
            onCancel()
        }
    }

    data class Confirm(
        override val message: String,
        private val onConfirm: () -> Unit,
        private val onCancel: () -> Unit
    ) : JsDialogRequest() {
        fun confirm() {
            if (resolved) return
            resolved = true
            onConfirm()
        }
        override fun cancel() {
            if (resolved) return
            resolved = true
            onCancel()
        }
    }

    data class Prompt(
        override val message: String,
        val defaultValue: String,
        private val onConfirm: (String) -> Unit,
        private val onCancel: () -> Unit
    ) : JsDialogRequest() {
        fun confirm(value: String) {
            if (resolved) return
            resolved = true
            onConfirm(value)
        }
        override fun cancel() {
            if (resolved) return
            resolved = true
            onCancel()
        }
    }
}

@Composable
internal fun JsDialogModal(
    request: JsDialogRequest,
    title: String,
    onDismiss: () -> Unit
) {
    var promptText by remember(request) {
        mutableStateOf((request as? JsDialogRequest.Prompt)?.defaultValue.orEmpty())
    }

    AlertDialog(
        onDismissRequest = {
            request.cancel()
            onDismiss()
        },
        title = { Text(title) },
        text = {
            Column {
                Text(request.message)
                if (request is JsDialogRequest.Prompt) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when (request) {
                    is JsDialogRequest.Alert -> request.confirm()
                    is JsDialogRequest.Confirm -> request.confirm()
                    is JsDialogRequest.Prompt -> request.confirm(promptText)
                }
                onDismiss()
            }) {
                Text("OK")
            }
        },
        dismissButton = if (request is JsDialogRequest.Alert) {
            null
        } else {
            {
                TextButton(onClick = {
                    request.cancel()
                    onDismiss()
                }) {
                    Text("Cancel")
                }
            }
        }
    )
}

internal data class PendingDownloadFile(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

/**
 * Bridges web `window.print()` and `blob:` / `data:` downloads from trusted
 * GitHub Pages origins to Android's native PrintManager and SAF CreateDocument flow.
 */
internal class WebAppNativeBridge(
    private val onPrintRequested: () -> Unit,
    private val onSaveFileRequested: (PendingDownloadFile) -> Unit,
    private val onError: (String) -> Unit
) {
    @JavascriptInterface
    fun printPage() {
        onPrintRequested()
    }

    @JavascriptInterface
    fun saveBase64File(base64Data: String, fileName: String?, mimeType: String?) {
        try {
            val cleanedBase64 = base64Data.substringAfter("base64,", base64Data).trim()
            if (cleanedBase64.isEmpty()) {
                onError("Exported file was empty.")
                return
            }
            // Rough decoded size check before allocating the full byte array
            val estimatedBytes = (cleanedBase64.length * 3L) / 4L
            if (estimatedBytes > MAX_BLOB_DOWNLOAD_BYTES) {
                onError("File is too large for in-app export. Open in browser to save it.")
                return
            }
            val bytes = Base64.decode(cleanedBase64, Base64.DEFAULT)
            val safeMime = mimeType
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.contains('/') }
                ?: "application/octet-stream"
            val safeName = sanitizeFileName(fileName, safeMime)
            onSaveFileRequested(PendingDownloadFile(safeName, safeMime, bytes))
        } catch (_: IllegalArgumentException) {
            onError("Could not decode exported file.")
        } catch (_: OutOfMemoryError) {
            onError("Not enough memory to save this file. Open in browser to download it.")
        }
    }

    @JavascriptInterface
    fun notifyDownloadError(message: String?) {
        onError(message?.takeIf { it.isNotBlank() } ?: "Unable to export file from web app.")
    }
}

internal fun buildFileChooserIntent(
    params: WebChromeClient.FileChooserParams?
): Intent {
    val allowMultiple = params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
    val acceptTypes = params?.acceptTypes
        .orEmpty()
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val resolvedMimes = mutableListOf<String>()
    var hasWildcardOrUnknown = acceptTypes.isEmpty()

    if (!hasWildcardOrUnknown) {
        val mimeMap = MimeTypeMap.getSingleton()
        for (raw in acceptTypes) {
            when {
                raw == "*/*" || raw == "*" -> {
                    hasWildcardOrUnknown = true
                    break
                }
                raw.contains('/') -> resolvedMimes.add(raw.lowercase(Locale.ROOT))
                raw.startsWith('.') -> {
                    val ext = raw.removePrefix(".").lowercase(Locale.ROOT)
                    val mapped = mimeMap.getMimeTypeFromExtension(ext)
                    if (mapped != null) {
                        resolvedMimes.add(mapped)
                    } else {
                        hasWildcardOrUnknown = true
                        break
                    }
                }
                else -> {
                    hasWildcardOrUnknown = true
                    break
                }
            }
        }
    }

    val distinctMimes = resolvedMimes.distinct()
    val docIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        if (hasWildcardOrUnknown || distinctMimes.isEmpty()) {
            type = "*/*"
        } else if (distinctMimes.size == 1) {
            type = distinctMimes.first()
        } else {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, distinctMimes.toTypedArray())
        }
        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple)
    }

    val title = params?.title?.takeIf { it.isNotBlank() } ?: "Select file"
    return Intent.createChooser(docIntent, title)
}

internal fun extractFileChooserUris(
    resultCode: Int,
    data: Intent?
): Array<Uri>? {
    if (resultCode != Activity.RESULT_OK || data == null) return null

    val clipData = data.clipData
    if (clipData != null && clipData.itemCount > 0) {
        val uris = buildList {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i)?.uri?.let(::add)
            }
        }
        if (uris.isNotEmpty()) return uris.toTypedArray()
    }

    data.data?.let { return arrayOf(it) }
    return WebChromeClient.FileChooserParams.parseResult(resultCode, data)
}

internal fun decodeDataUrl(
    dataUrl: String,
    contentDisposition: String?,
    fallbackMime: String?
): PendingDownloadFile? {
    if (!dataUrl.startsWith("data:", ignoreCase = true)) return null
    val commaIdx = dataUrl.indexOf(',')
    if (commaIdx <= 4) return null

    val header = dataUrl.substring(5, commaIdx)
    val payload = dataUrl.substring(commaIdx + 1)
    val isBase64 = header.endsWith(";base64", ignoreCase = true)
    val headerWithoutBase64 = if (isBase64) header.dropLast(7) else header
    val mimePart = headerWithoutBase64
        .substringBefore(';')
        .trim()
        .takeIf { it.contains('/') }
        ?: fallbackMime?.takeIf { it.contains('/') }
        ?: "application/octet-stream"

    val bytes = runCatching {
        if (isBase64) {
            val est = (payload.length * 3L) / 4L
            if (est > MAX_BLOB_DOWNLOAD_BYTES) return null
            Base64.decode(payload, Base64.DEFAULT)
        } else {
            // Bound raw length before replacing/decoding to prevent OOM on giant malformed data URIs.
            if (payload.length > MAX_BLOB_DOWNLOAD_BYTES * 3L) return null
            // Preserve literal '+' characters in non-base64 data URIs (unlike query strings).
            val decoded = URLDecoder.decode(payload.replace("+", "%2B"), Charsets.UTF_8.name())
            val b = decoded.toByteArray(Charsets.UTF_8)
            if (b.size > MAX_BLOB_DOWNLOAD_BYTES) return null
            b
        }
    }.getOrNull() ?: return null

    val guessed = URLUtil.guessFileName("download", contentDisposition, mimePart)
    return PendingDownloadFile(
        fileName = sanitizeFileName(guessed, mimePart),
        mimeType = mimePart,
        bytes = bytes
    )
}

internal fun sanitizeFileName(rawName: String?, mimeType: String): String {
    val cleaned = rawName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.replace(Regex("[\\u0000-\\u001F\\u007F\"<>:|?*]"), "_")
        ?.trim()
        ?.trimStart('.')
        ?.takeIf { it.isNotBlank() }

    if (cleaned != null) {
        return if (cleaned.length <= 120) cleaned else {
            val dotIdx = cleaned.lastIndexOf('.')
            if (dotIdx > 0 && cleaned.length - dotIdx <= 12) {
                val ext = cleaned.substring(dotIdx)
                cleaned.take(120 - ext.length) + ext
            } else {
                cleaned.take(120)
            }
        }
    }

    val ext = MimeTypeMap.getSingleton()?.getExtensionFromMimeType(mimeType)
    return if (!ext.isNullOrBlank()) "export.$ext" else "export.bin"
}

private val SAFE_EXTERNAL_SCHEMES = setOf("mailto", "tel", "geo", "sms")
private val SAFE_OPEN_LINK_SCHEMES = setOf("https", "http", "mailto", "tel", "geo", "sms")

internal fun isSafeHttpsUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.any { it == '\r' || it == '\n' }) return false
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.userInfo == null
}

internal fun isSafeExternalScheme(scheme: String?): Boolean {
    return scheme?.lowercase(Locale.ROOT) in SAFE_EXTERNAL_SCHEMES
}

internal fun isSafeOpenLinkUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.any { it == '\r' || it == '\n' }) return false
    val scheme = trimmed.substringBefore(':', "").lowercase(Locale.ROOT)
    if (scheme !in SAFE_OPEN_LINK_SCHEMES) return false
    return if (scheme == "http" || scheme == "https") {
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        !uri.host.isNullOrBlank()
    } else {
        trimmed.length > scheme.length + 1
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun printWebViewPage(context: Context, webView: WebView, title: String) {
    runCatching {
        val printContext: Context = context.findActivity() ?: context
        val printManager = printContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = title.ifBlank { "Web App" }
        val adapter = webView.createPrintDocumentAdapter(jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}

internal const val PRINT_AND_BLOB_BOOTSTRAP_JS = """
(function() {
  if (window.__dlHubInstalled) return;
  window.__dlHubInstalled = true;
  window.__dlLastDownloadName = "";
  document.addEventListener('click', function(e) {
    try {
      var el = e.target;
      while (el && el.tagName !== 'A') el = el.parentElement;
      if (el && el.hasAttribute('download')) {
        window.__dlLastDownloadName = el.getAttribute('download') || "";
      }
    } catch (_) {}
  }, true);
  if (window.__dlHub && typeof window.__dlHub.printPage === 'function') {
    window.print = function() {
      window.__dlHub.printPage();
    };
  }
})();
"""

internal fun buildBlobFetchJs(
    blobUrl: String,
    contentDisposition: String?,
    fallbackMime: String?
): String {
    val safeUrl = JSONObject.quote(blobUrl)
    val safeSuggested = JSONObject.quote(
        URLUtil.guessFileName(blobUrl, contentDisposition, fallbackMime).takeIf {
            !it.startsWith("downloadfile", ignoreCase = true)
        }.orEmpty()
    )
    val safeMime = JSONObject.quote(fallbackMime.orEmpty())
    return """
    (function() {
      var targetUrl = $safeUrl;
      var suggested = $safeSuggested || window.__dlLastDownloadName || "";
      var fallbackMime = $safeMime || "application/octet-stream";
      fetch(targetUrl).then(function(resp) {
        if (!resp.ok) throw new Error("Failed to read file data.");
        return resp.blob();
      }).then(function(blob) {
        if (blob.size > $MAX_BLOB_DOWNLOAD_BYTES) {
          if (window.__dlHub) window.__dlHub.notifyDownloadError("File is too large for in-app export. Open in browser to save it.");
          return;
        }
        var reader = new FileReader();
        reader.onloadend = function() {
          if (window.__dlHub && typeof reader.result === 'string') {
            window.__dlHub.saveBase64File(reader.result, suggested, blob.type || fallbackMime);
          }
        };
        reader.onerror = function() {
          if (window.__dlHub) window.__dlHub.notifyDownloadError("Could not read exported file.");
        };
        reader.readAsDataURL(blob);
      }).catch(function(err) {
        if (window.__dlHub) window.__dlHub.notifyDownloadError((err && err.message) ? err.message : "Export failed. Open in browser to save it.");
      });
    })();
    """.trimIndent()
}
