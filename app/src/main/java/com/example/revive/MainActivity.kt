package com.example.revive

import android.accounts.AccountManager
import android.accounts.Account
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.widget.NumberPicker
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.revive.databinding.ActivityMainBinding
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.common.AccountPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : FilePicker() {

    private var currentDate: Calendar? = null
    private val httpClient = OkHttpClient()

    // layout/activity_main.xml -> ActivityMainBinding usw.
    private lateinit var binding: ActivityMainBinding

    private val accountPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val accountName = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
                if (accountName != null) {
                    loadGooglePhoto(accountName)
                }
            }
        }

    @SuppressLint("ClickableViewAccessibility") // OnSwipeTouchListener calls performClick for taps.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Zugriff auf Steuerelemente via binding
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Get date of last year
        val wantedDate = Calendar.getInstance()
        wantedDate.add(Calendar.YEAR, -1)

        // Set text information
        val mainText = binding.contentMain.mainText
        val diaryText = "Heute vor einem Jahr ${findText(wantedDate)}"
        mainText.text = diaryText

        // Set gestures
        mainText.setOnTouchListener(object : OnSwipeTouchListener(this@MainActivity) {
            override fun onSwipeRight() {
                changeDisplayedDateBy(-1)
            }

            override fun onSwipeLeft() {
                changeDisplayedDateBy(1)
            }

            override fun onSwipeTop() {
                val intent = Intent(this@MainActivity, DreamActivity::class.java)
                startActivity(intent)
            }
        })

        // Set image
        val mainImage = binding.contentMain.mainImage
        mainImage.setImageResource(R.drawable.placeholder)

        // Set Float Action Buttons
        binding.jumpToDateButton.setOnClickListener { openYearSelection() }
        binding.setDateButton.setOnClickListener { openCalendar() }
        binding.resetButton.setOnClickListener { resetApp() }

    }

    private fun resetApp() {
        val intent = Intent(this, MainActivity::class.java)
        this.startActivity(intent)
        ActivityCompat.finishAffinity(this)
    }

    private fun openCalendar() {
        // Get current date
        val now = Calendar.getInstance()
        val yearNow = now.get(Calendar.YEAR)
        val monthNow = now.get(Calendar.MONTH)
        val dayNow = now.get(Calendar.DAY_OF_MONTH)

        // Open Datepicker
        val datePickerDialog = DatePickerDialog(
            this@MainActivity, { _, year, month, dayOfMonth ->
                setTextByCalendarDate(year, month, dayOfMonth)
            }, yearNow, monthNow, dayNow
        )
        datePickerDialog.show()
    }

    private fun setTextByCalendarDate(year: Int, month: Int, dayOfMonth: Int) {
        val wantedDate = Calendar.getInstance().apply {
            clear()
            set(year, month, dayOfMonth)
        }

        val wantedDateFormatted =
            SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(wantedDate.time)
        val mainText = binding.contentMain.mainText
        val diaryText = "Am $wantedDateFormatted ${findText(wantedDate)}"
        mainText.text = diaryText
    }

    private fun changeDisplayedDateBy(days: Int) {
        val date = currentDate ?: return
        date.add(Calendar.DAY_OF_MONTH, days)
        setTextByCalendarDate(
            date.get(Calendar.YEAR),
            date.get(Calendar.MONTH),
            date.get(Calendar.DAY_OF_MONTH),
        )
    }

    private fun openYearSelection() {
        // Get current date
        val now = Calendar.getInstance()
        val yearNow = now.get(Calendar.YEAR)
        val monthNow = now.get(Calendar.MONTH)
        val dayNow = now.get(Calendar.DAY_OF_MONTH)

        // Open Numberpicker
        val numberPicker = NumberPicker(this)

        numberPicker.minValue = 2014
        numberPicker.maxValue = yearNow
        numberPicker.wrapSelectorWheel = true
        numberPicker.value = yearNow - 2

        val builder = AlertDialog.Builder(this)
        builder.setTitle("Wähle ein Jahr")

        builder.setPositiveButton("OK") { _, _ ->
            setTextByCalendarDate(numberPicker.value, monthNow, dayNow)
        }
        builder.setNegativeButton("Abbrechen", null)

        builder.setView(numberPicker)
        builder.show()
    }

    private fun findText(wantedDate: Calendar): String {
        // get text file from internal storage
        val fileText: List<String> = readDiary("tagebuch", this)

        val wantedDateFormatted =
            SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(wantedDate.time)
        val diaryText = fileText.find { it.contains(wantedDateFormatted) }
        this.currentDate = wantedDate
        return diaryText?.substringAfter(wantedDateFormatted)?.removePrefix("_")?.trimStart()
            ?: "gab es keinen Eintrag."
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // Inflate the menu; this adds items to the action bar if it is present.
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        return when (item.itemId) {
            R.id.action_settings -> true
            R.id.action_search -> openSearchBar()
            R.id.action_select_diary_documents -> {
                updateDiaryFromDrive("tagebuch.txt", chooseDocuments = true)
                true
            }
            R.id.action_select_dream_diary_documents -> {
                updateDiaryFromDrive("traumtagebuch.txt", chooseDocuments = true)
                true
            }

            R.id.action_connect_google_photos -> {
                val options = AccountPicker.AccountChooserOptions.Builder()
                    .setAllowableAccountsTypes(listOf(GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE))
                    .build()
                val intent = AccountPicker.newChooseAccountIntent(options)
                accountPickerLauncher.launch(intent)
                true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openSearchBar(): Boolean {
        onSearchRequested()
        return true
    }

    private fun loadGooglePhoto(accountName: String) {
        lifecycleScope.launch {
            try {
                val baseUrl = withContext(Dispatchers.IO) {
                    fetchGooglePhotoUrl(accountName)
                }
                if (baseUrl == null) {
                    Toast.makeText(
                        this@MainActivity,
                        "No photo found for this date",
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    Glide.with(this@MainActivity)
                        .load(baseUrl)
                        .into(binding.contentMain.mainImage)
                }
            } catch (exception: Exception) {
                if (exception is CancellationException) throw exception
                Log.e(TAG, "Failed to fetch a Google Photos image.", exception)
                Toast.makeText(
                    this@MainActivity,
                    "Could not load a photo from Google Photos",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun fetchGooglePhotoUrl(accountName: String): String? {
        val account = Account(accountName, GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE)
        val token = GoogleAuthUtil.getToken(
            applicationContext,
            account,
            "oauth2:https://www.googleapis.com/auth/photoslibrary.readonly",
        )
        val wantedDate = Calendar.getInstance().apply {
            add(Calendar.YEAR, -1)
        }
        val date = JSONObject()
            .put("year", wantedDate.get(Calendar.YEAR))
            .put("month", wantedDate.get(Calendar.MONTH) + 1)
            .put("day", wantedDate.get(Calendar.DAY_OF_MONTH))
        val requestBody = JSONObject()
            .put("filters", JSONObject().put("dateFilter", JSONObject().put("dates", date)))
            .toString()
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://photoslibrary.googleapis.com/v1/mediaItems:search")
            .header("Authorization", "Bearer $token")
            .post(requestBody)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Google Photos request failed with HTTP ${response.code}.")
            }
            val responseBody = response.body?.string()
                ?: throw IOException("Google Photos returned an empty response.")
            val mediaItems = JSONObject(responseBody).optJSONArray("mediaItems")
                ?: return null
            return if (mediaItems.length() == 0) {
                null
            } else {
                mediaItems.getJSONObject(0).getString("baseUrl")
            }
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }

}
