package com.example.testapp

import android.app.AlertDialog
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import android.view.MenuItem
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.navigation.NavigationView

import com.google.android.material.appbar.MaterialToolbar
import androidx.appcompat.app.ActionBarDrawerToggle
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File


data class PushUpEntry(val date: String, val count: Int)

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView

    // Register file picker for Import
    private val importFilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { restoreDataFromUri(it) }
    }


    private lateinit var prefs: SharedPreferences
    private var todayCount = 0
    private var totalCount = 0

    private val todayKey: String
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

    private val countsList = mutableListOf<PushUpEntry>()
    private lateinit var gridView: GridView
    private lateinit var adapter: ArrayAdapter<String>   // show formatted strings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawerLayout)
        navigationView = findViewById(R.id.navigationView)
        val toolbar: MaterialToolbar = findViewById(R.id.toolbar)

        setSupportActionBar(toolbar)

        // Add hamburger icon
        val toggle = ActionBarDrawerToggle(
            this, drawerLayout, toolbar,
            R.string.navigation_drawer_open,
            R.string.navigation_drawer_close
        )
        drawerLayout.addDrawerListener(toggle)
        toggle.syncState()

        // Explicitly enable home button
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeButtonEnabled(true)

        navigationView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_export -> {
                    exportData()
                    drawerLayout.closeDrawers()
                    true
                }
                R.id.nav_import -> {
                    // ✅ Launch system file picker
                    importFilePicker.launch(arrayOf("application/json"))
                    drawerLayout.closeDrawers()
                    true
                }
                else -> false
            }
        }






        prefs = getSharedPreferences("PushUpsData", MODE_PRIVATE)

        val btnAdd = findViewById<Button>(R.id.btnAdd)
        val txtToday = findViewById<TextView>(R.id.txtToday)
        val txtTotal = findViewById<TextView>(R.id.txtTotal)
        gridView = findViewById(R.id.gridView)

        // Reset today’s count if date changed
        val lastDate = prefs.getString("lastDate", "")
        if (lastDate != todayKey) {
            todayCount = 0
            prefs.edit().putString("lastDate", todayKey).apply()
        } else {
            todayCount = prefs.getInt("todayCount", 0)
        }

        totalCount = prefs.getInt("total", 0)

        // Load history list safely
        val savedJson = prefs.getString("countsList", "[]") ?: "[]"
        val jsonArray = try { JSONArray(savedJson) } catch (e: Exception) { JSONArray() }
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            countsList.add(PushUpEntry(obj.getString("date"), obj.getInt("count")))
        }

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        gridView.adapter = adapter

        txtToday.text = "Today: $todayCount"
        txtTotal.text = "Total: $totalCount"

        refreshGrid()

        btnAdd.setOnClickListener {
            val input = EditText(this)
            input.inputType = InputType.TYPE_CLASS_NUMBER

            AlertDialog.Builder(this)
                .setTitle("How many push-ups?")
                .setView(input)
                .setPositiveButton("Save") { _, _ ->
                    val count = input.text.toString().toIntOrNull() ?: 0
                    todayCount += count
                    totalCount += count
                    val entry = PushUpEntry(todayKey, count)
                    countsList.add(entry)

                    txtToday.text = "Today: $todayCount"
                    txtTotal.text = "Total: $totalCount"

                    saveCounts()
                    refreshGrid()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun saveCounts() {
        val jsonArray = JSONArray()
        countsList.forEach {
            val obj = JSONObject()
            obj.put("date", it.date)
            obj.put("count", it.count)
            jsonArray.put(obj)
        }

        prefs.edit()
            .putInt("todayCount", todayCount)
            .putInt("total", totalCount)
            .putString("lastDate", todayKey)
            .putString("countsList", jsonArray.toString())
            .apply()
    }

    private fun refreshGrid() {
        // ✅ Group by date, sum counts, sort latest first
        val grouped = countsList.groupBy { it.date }
            .map { (date, entries) -> date to entries.sumOf { it.count } }
            .sortedByDescending { it.first }   // latest date first

        val displayList = grouped.map { "${it.first} : ${it.second}" }

        adapter.clear()
        adapter.addAll(displayList)
        adapter.notifyDataSetChanged()
    }
    private fun exportData() {
        val jsonArray = JSONArray()
        countsList.forEach {
            val obj = JSONObject()
            obj.put("date", it.date)
            obj.put("count", it.count)
            jsonArray.put(obj)
        }

        val backupJson = JSONObject()
        backupJson.put("todayCount", todayCount)
        backupJson.put("totalCount", totalCount)
        backupJson.put("countsList", jsonArray)

        // ✅ Save into Downloads folder
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = File(downloads, "pushups_backup.json")
        file.writeText(backupJson.toString())

        Toast.makeText(this, "Exported to Downloads/pushups_backup.json", Toast.LENGTH_LONG).show()
    }

    private fun restoreDataFromUri(uri: Uri) {
        try {
            val inputStream = contentResolver.openInputStream(uri)
            val backupJson = JSONObject(inputStream?.bufferedReader()?.readText() ?: "{}")

            todayCount = backupJson.getInt("todayCount")
            totalCount = backupJson.getInt("totalCount")

            countsList.clear()
            val jsonArray = backupJson.getJSONArray("countsList")
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                countsList.add(PushUpEntry(obj.getString("date"), obj.getInt("count")))
            }

            saveCounts()
            refreshGrid()
            Toast.makeText(this, "Data imported successfully", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
