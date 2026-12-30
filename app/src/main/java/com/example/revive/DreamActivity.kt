package com.example.revive

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.NumberPicker
import androidx.core.app.ActivityCompat
import com.example.revive.databinding.ActivityDreamBinding
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale


class DreamActivity : FilePicker() {

    private var currentDate: Calendar? = null

    // layout/activity_main.xml -> ActivityMainBinding usw.
    private lateinit var binding: ActivityDreamBinding

    @SuppressLint("ClickableViewAccessibility") // OnSwipeTouchListener calls performClick for taps.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Zugriff auf Steuerelemente via binding
        binding = ActivityDreamBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Get date of last year
        val wantedDate = Calendar.getInstance()
        wantedDate.add(Calendar.YEAR, -1)

        // Set text information
        val mainText = binding.contentMain.mainText
        val dreamDescription = findText(wantedDate)
        val diaryText = dreamDescription?.let {
            "Heute vor einem Jahr hast du geträumt, dass $it"
        } ?: "Heute vor einem Jahr hast du nichts geträumt."
        mainText.text = diaryText

        // Set gestures
        mainText.setOnTouchListener(object : OnSwipeTouchListener(this@DreamActivity) {
            override fun onSwipeRight() {
                changeDisplayedDateBy(-1)
            }

            override fun onSwipeLeft() {
                changeDisplayedDateBy(1)
            }

            override fun onSwipeBottom() {
                val intent = Intent(this@DreamActivity, MainActivity::class.java)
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
        val intent = Intent(this, DreamActivity::class.java)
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
            this@DreamActivity, { _, year, month, dayOfMonth ->
                setTextByCalendarDate(year, month, dayOfMonth)
            }, yearNow, monthNow, dayNow
        )
        datePickerDialog.show()
    }

    fun setTextByCalendarDate(year: Int, month: Int, dayOfMonth: Int) {
        val wantedDate = Calendar.getInstance().apply {
            clear()
            set(year, month, dayOfMonth)
        }

        val wantedDateFormatted =
            SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(wantedDate.time)
        val mainText = binding.contentMain.mainText
        val dreamDescription = findText(wantedDate)
        val diaryText = dreamDescription?.let {
            "Am $wantedDateFormatted hast du geträumt, dass $it"
        } ?: "Am $wantedDateFormatted hast du nichts geträumt."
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

    private fun findText(wantedDate: Calendar): String? {
        // get text file from Google Drive
        val fileText: List<String> = readDiary("traumtagebuch", this)
        val wantedDateFormatted =
            SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(wantedDate.time)
        val diaryText = fileText.find { it.contains(wantedDateFormatted) }
        this.currentDate = wantedDate
        return diaryText?.substringAfter(wantedDateFormatted)?.removePrefix("_")?.trimStart()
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
                return true
            }
            R.id.action_select_dream_diary_documents -> {
                updateDiaryFromDrive("traumtagebuch.txt", chooseDocuments = true)
                return true
            }

            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openSearchBar(): Boolean {
        onSearchRequested()
        return true
    }
}
