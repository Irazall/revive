package com.example.revive

import android.net.Uri
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.io.IOException

open class FilePicker : AppCompatActivity() {
    private var destinationFileName: String? = null

    private val filePickerLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val fileName = destinationFileName
            destinationFileName = null
            if (uri != null && fileName != null) {
                saveFileToInternalStorage(uri, fileName)
            }
        }

    protected fun openFilePickerAndSaveToInternalStorage(fileName: String) {
        require(fileName == DIARY_FILE || fileName == DREAM_DIARY_FILE) {
            "Unsupported diary file: $fileName"
        }
        destinationFileName = fileName
        filePickerLauncher.launch(arrayOf("text/plain"))
    }

    private fun saveFileToInternalStorage(uri: Uri, fileName: String) {
        val temporaryFile = File(filesDir, "$fileName.tmp")
        try {
            val inputStream = contentResolver.openInputStream(uri)
                ?: throw IOException("The selected diary file could not be opened.")
            inputStream.use { input ->
                temporaryFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (!temporaryFile.renameTo(File(filesDir, fileName))) {
                throw IOException("The selected diary file could not be saved.")
            }
            Toast.makeText(this, "(Traum-)Tagebuch aktualisiert", Toast.LENGTH_SHORT).show()
        } catch (_: IOException) {
            temporaryFile.delete()
            Toast.makeText(this, "Tagebuch konnte nicht aktualisiert werden", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val DIARY_FILE = "tagebuch.txt"
        private const val DREAM_DIARY_FILE = "traumtagebuch.txt"
    }
}