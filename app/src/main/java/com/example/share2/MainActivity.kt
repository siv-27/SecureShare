package com.example.share2

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private var selectedInputUris: List<Uri> = listOf()
    private var pickedAction: ActionType? = null

    private enum class ActionType { LOCK, UNLOCK }

    private val pickMultiplePdfLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            if (uris.isNotEmpty()) {
                selectedInputUris = uris
                askPasswordAndCreateOutput()
            }
        }

    private val createPdfLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
            uri?.let { outputUri ->
                askPassword { pwd ->
                    lifecycleScope.launch {
                        selectedInputUris.forEach { inputUri ->
                            val outputName = generateOutputName(inputUri)
                            createAndLockUnlockPdf(inputUri, outputUri, pwd)
                        }
                    }
                }
            }
        }

    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AppDatabase.getDatabase(this)

        val btnLock = findViewById<Button>(R.id.btnLockPdf)
        val btnUnlock = findViewById<Button>(R.id.btnUnlockPdf)
        val btnHistory = findViewById<Button>(R.id.btnHistory)

        btnLock.setOnClickListener {
            pickedAction = ActionType.LOCK
            pickMultiplePdfLauncher.launch(arrayOf("application/pdf"))
        }

        btnUnlock.setOnClickListener {
            pickedAction = ActionType.UNLOCK
            pickMultiplePdfLauncher.launch(arrayOf("application/pdf"))
        }

        btnHistory.setOnClickListener {
            showHistory()
        }
    }

    // Ask password dialog
    private fun askPassword(onSubmit: (String) -> Unit) {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle("Enter Password")
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                val pwd = input.text.toString()
                if (pwd.isNotEmpty()) onSubmit(pwd)
                else Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // After picking PDFs
    private fun askPasswordAndCreateOutput() {
        val defaultName = if (pickedAction == ActionType.LOCK) "locked.pdf" else "unlocked.pdf"
        createPdfLauncher.launch(defaultName)
    }

    // Generate improved output name
    private fun generateOutputName(inputUri: Uri): String {
        val name = inputUri.lastPathSegment?.substringAfterLast("/") ?: "file"
        return if (pickedAction == ActionType.LOCK) "locked_$name" else "unlocked_$name"
    }

    // Lock or Unlock single PDF
    private suspend fun createAndLockUnlockPdf(inputUri: Uri, outputUri: Uri, password: String) {
        try {
            withContext(Dispatchers.IO) {
                contentResolver.openInputStream(inputUri)?.use { input ->
                    val doc = if (pickedAction == ActionType.LOCK) {
                        PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly())
                    } else {
                        PDDocument.load(input, password)
                    }

                    if (pickedAction == ActionType.LOCK) {
                        val perms = AccessPermission()
                        val spp = StandardProtectionPolicy(password, password, perms)
                        spp.encryptionKeyLength = 128
                        doc.protect(spp)
                    } else {
                        doc.isAllSecurityToBeRemoved = true
                    }

                    contentResolver.openOutputStream(outputUri)?.use { out -> doc.save(out) }
                    doc.close()

                    // Save history
                    db.pdfHistoryDao().insert(
                        PdfHistory(
                            fileName = generateOutputName(inputUri),
                            action = pickedAction.toString(),
                            timestamp = System.currentTimeMillis()
                        )
                    )
                }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MainActivity, "Operation successful", Toast.LENGTH_SHORT).show()
                askToShare(outputUri, "application/pdf")
            }
        } catch (e: IOException) {
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Ask to share
    private fun askToShare(uri: Uri, type: String) {
        AlertDialog.Builder(this)
            .setMessage("Do you want to share the file?")
            .setPositiveButton("Yes") { _, _ -> shareFile(uri, type) }
            .setNegativeButton("No", null)
            .show()
    }

    private fun shareFile(uri: Uri, type: String) {
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, uri)
            this.type = type
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share via"))
    }

    // Show history in dialog
    private fun showHistory() {
        lifecycleScope.launch {
            val histories = db.pdfHistoryDao().getAll()
            val sb = StringBuilder()
            val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
            histories.forEach {
                sb.append("${it.fileName} - ${it.action} - ${sdf.format(Date(it.timestamp))}\n")
            }

            withContext(Dispatchers.Main) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("History")
                    .setMessage(sb.toString())
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }
}
