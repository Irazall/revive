package com.example.revive

import android.net.Uri
import android.os.Bundle
import android.system.Os
import android.util.Log
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

open class FilePicker : AppCompatActivity() {
    private var pendingFileName: String? = null
    private var forceDocumentSelection = false
    private val httpClient = OkHttpClient()

    private val authorizationLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                try {
                    val authorizationResult =
                        Identity.getAuthorizationClient(this)
                            .getAuthorizationResultFromIntent(result.data)
                    onDriveAuthorized(authorizationResult.accessToken)
                } catch (exception: ApiException) {
                    failImport(exception)
                }
            } else {
                clearPendingImport()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingFileName = savedInstanceState?.getString(STATE_PENDING_FILE_NAME)
        forceDocumentSelection = savedInstanceState?.getBoolean(STATE_FORCE_SELECTION) ?: false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_PENDING_FILE_NAME, pendingFileName)
        outState.putBoolean(STATE_FORCE_SELECTION, forceDocumentSelection)
        super.onSaveInstanceState(outState)
    }

    protected fun updateDiaryFromDrive(fileName: String, chooseDocuments: Boolean = false) {
        require(fileName == DIARY_FILE || fileName == DREAM_DIARY_FILE) {
            "Unsupported diary file: $fileName"
        }
        pendingFileName = fileName
        forceDocumentSelection = chooseDocuments
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_READ_ONLY_SCOPE)))
            .build()

        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener(this) { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent == null) {
                        failImport(IOException("Google authorization returned no consent screen."))
                    } else {
                        authorizationLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                        )
                    }
                } else {
                    onDriveAuthorized(result.accessToken)
                }
            }
            .addOnFailureListener(this, ::failImport)
    }

    private fun onDriveAuthorized(accessToken: String?) {
        val fileName = pendingFileName ?: return
        if (accessToken.isNullOrBlank()) {
            failImport(IOException("Google authorization returned an empty access token."))
            return
        }

        val savedIds = readSelectedDocumentIds(fileName)
        if (!forceDocumentSelection && savedIds.isNotEmpty()) {
            exportSelectedDocuments(accessToken, fileName, savedIds)
        } else {
            loadAvailableDocuments(accessToken, fileName, savedIds)
        }
    }

    private fun loadAvailableDocuments(
        accessToken: String,
        fileName: String,
        previouslySelectedIds: List<String>,
    ) {
        lifecycleScope.launch {
            try {
                val documents = withContext(Dispatchers.IO) {
                    fetchGoogleDocs(accessToken)
                }
                if (documents.isEmpty()) {
                    failImport(IOException("No Google Docs were found in this Drive account."))
                } else {
                    showDocumentSelection(
                        accessToken,
                        fileName,
                        documents,
                        previouslySelectedIds.toSet(),
                    )
                }
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                failImport(exception)
            }
        }
    }

    private fun showDocumentSelection(
        accessToken: String,
        fileName: String,
        documents: List<DriveDocument>,
        previouslySelectedIds: Set<String>,
    ) {
        val selected = BooleanArray(documents.size) { index ->
            documents[index].id in previouslySelectedIds
        }
        AlertDialog.Builder(this)
            .setTitle(ImportTarget.fromFileName(fileName).selectionTitle)
            .setMultiChoiceItems(documents.map { it.name }.toTypedArray(), selected) { _, index, checked ->
                selected[index] = checked
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> clearPendingImport() }
            .setPositiveButton(R.string.drive_import_selected) { _, _ ->
                val selectedIds = documents.indices
                    .filter { selected[it] }
                    .map { documents[it].id }
                if (selectedIds.isEmpty()) {
                    failImport(IOException("Select at least one Google Doc to import."))
                } else {
                    saveSelectedDocumentIds(fileName, selectedIds)
                    exportSelectedDocuments(accessToken, fileName, selectedIds)
                }
            }
            .setOnCancelListener { clearPendingImport() }
            .show()
    }

    private fun exportSelectedDocuments(
        accessToken: String,
        fileName: String,
        documentIds: List<String>,
    ) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    replaceDiaryWithDriveExports(accessToken, documentIds, fileName)
                }
                val target = ImportTarget.fromFileName(fileName)
                Toast.makeText(this@FilePicker, target.completeMessage, Toast.LENGTH_SHORT).show()
                clearPendingImport()
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                failImport(exception)
            }
        }
    }

    private fun fetchGoogleDocs(accessToken: String): List<DriveDocument> {
        val documents = mutableListOf<DriveDocument>()
        var pageToken: String? = null
        do {
            val url = DRIVE_FILES_URL.toUri().buildUpon()
                .appendQueryParameter(
                    "q",
                    "mimeType = '$GOOGLE_DOCS_MIME_TYPE' and trashed = false",
                )
                .appendQueryParameter("fields", "nextPageToken,files(id,name)")
                .appendQueryParameter("pageSize", PAGE_SIZE.toString())
                .appendQueryParameter("orderBy", "name")
                .appendQueryParameter("supportsAllDrives", "true")
                .appendQueryParameter("includeItemsFromAllDrives", "true")
                .apply {
                    pageToken?.let { appendQueryParameter("pageToken", it) }
                }
                .build()
                .toString()
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Google Drive list request failed: HTTP ${response.code}.")
                }
                val body = response.body.string()
                val json = JSONObject(body)
                val files = json.optJSONArray("files") ?: JSONArray()
                for (index in 0 until files.length()) {
                    val file = files.getJSONObject(index)
                    documents += DriveDocument(file.getString("id"), file.getString("name"))
                }
                pageToken = json.optString("nextPageToken").takeIf(String::isNotBlank)
            }
        } while (pageToken != null)
        return documents
    }

    private fun replaceDiaryWithDriveExports(
        accessToken: String,
        documentIds: List<String>,
        fileName: String,
    ) {
        val destination = File(filesDir, fileName)
        val temporaryFile = File(filesDir, "$fileName.tmp")
        try {
            temporaryFile.outputStream().buffered().use { output ->
                documentIds.forEachIndexed { index, documentId ->
                    if (index > 0) output.write('\n'.code)
                    exportDocumentAsText(accessToken, documentId, output)
                }
            }
            Os.rename(temporaryFile.absolutePath, destination.absolutePath)
        } catch (exception: Exception) {
            temporaryFile.delete()
            throw exception
        }
    }

    private fun exportDocumentAsText(accessToken: String, documentId: String, output: OutputStream) {
        val url = "$DRIVE_FILES_URL/${Uri.encode(documentId)}/export".toUri()
            .buildUpon()
            .appendQueryParameter("mimeType", "text/plain")
            .build()
            .toString()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Google Drive export failed: HTTP ${response.code}.")
            }
            response.body.byteStream().use { it.copyTo(output) }
        }
    }

    private fun readSelectedDocumentIds(fileName: String): List<String> {
        val stored = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getString(selectedDocumentIdsKey(fileName), null)
            ?: return emptyList()
        return try {
            val json = JSONArray(stored)
            List(json.length()) { index -> json.getString(index) }
        } catch (exception: Exception) {
            Log.w(TAG, "Saved Google Drive document selection was invalid.", exception)
            emptyList()
        }
    }

    private fun saveSelectedDocumentIds(fileName: String, documentIds: List<String>) {
        val json = JSONArray()
        documentIds.forEach(json::put)
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE).edit {
            putString(selectedDocumentIdsKey(fileName), json.toString())
        }
    }

    private fun selectedDocumentIdsKey(fileName: String) = "selected_drive_docs_$fileName"

    private fun failImport(exception: Exception) {
        val fileName = pendingFileName
        if (fileName == null) {
            Log.e(TAG, "Google Drive authorization or import failed.", exception)
            return
        }
        val target = ImportTarget.fromFileName(fileName)
        Log.e(TAG, "Could not import ${target.description} from Google Drive.", exception)
        Toast.makeText(this, target.failedMessage, Toast.LENGTH_LONG).show()
        clearPendingImport()
    }

    private fun clearPendingImport() {
        pendingFileName = null
        forceDocumentSelection = false
    }

    private data class DriveDocument(val id: String, val name: String)

    private data class ImportTarget(
        val description: String,
        val selectionTitle: Int,
        val completeMessage: Int,
        val failedMessage: Int,
    ) {
        companion object {
            fun fromFileName(fileName: String): ImportTarget = when (fileName) {
                DIARY_FILE -> ImportTarget(
                    description = "diary",
                    selectionTitle = R.string.drive_choose_diary_documents,
                    completeMessage = R.string.diary_import_complete,
                    failedMessage = R.string.diary_import_failed,
                )
                DREAM_DIARY_FILE -> ImportTarget(
                    description = "dream diary",
                    selectionTitle = R.string.drive_choose_dream_diary_documents,
                    completeMessage = R.string.dream_diary_import_complete,
                    failedMessage = R.string.dream_diary_import_failed,
                )
                else -> error("Unsupported diary file: $fileName")
            }
        }
    }

    companion object {
        private const val TAG = "FilePicker"
        private const val STATE_PENDING_FILE_NAME = "pending_drive_import_file"
        private const val STATE_FORCE_SELECTION = "force_drive_selection"
        private const val PREFERENCES_NAME = "drive_diary_selection"
        private const val DIARY_FILE = "tagebuch.txt"
        private const val DREAM_DIARY_FILE = "traumtagebuch.txt"
        private const val GOOGLE_DOCS_MIME_TYPE = "application/vnd.google-apps.document"
        private const val DRIVE_READ_ONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val PAGE_SIZE = 1000
    }
}
