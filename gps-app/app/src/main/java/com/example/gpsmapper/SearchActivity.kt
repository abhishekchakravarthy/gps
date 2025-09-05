package com.example.gpsmapper

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import android.text.TextWatcher
import android.text.Editable
import android.util.Log
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import java.net.HttpURLConnection
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import kotlinx.coroutines.*
import kotlinx.coroutines.delay

import com.example.gpsmapper.AddressSuggestionsAdapter

class SearchActivity : AppCompatActivity() {
    
    private lateinit var searchInput: TextInputEditText
    private lateinit var searchResultsRecyclerView: RecyclerView
    private lateinit var resultsContainer: LinearLayout
    private lateinit var loadingContainer: LinearLayout
    private lateinit var progressContainer: LinearLayout
    private lateinit var searchProgressBar: ProgressBar
    private lateinit var helpContainer: LinearLayout
    
    private var searchHandler = Handler(Looper.getMainLooper())
    private var searchRunnable: Runnable? = null
    private var addressSuggestions = mutableListOf<AddressSuggestion>()
    
    companion object {
        private const val TAG = "SearchActivity"
        private const val SEARCH_DELAY_MS = 500L
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        
        initializeViews()
        setupRecyclerView()
        setupSearchInput()
        setupBackButton()
    }
    
    private fun initializeViews() {
        searchInput = findViewById(R.id.searchInput)
        searchResultsRecyclerView = findViewById(R.id.searchResultsRecyclerView)
        resultsContainer = findViewById(R.id.resultsContainer)
        loadingContainer = findViewById(R.id.loadingContainer)
        progressContainer = findViewById(R.id.progressContainer)
        searchProgressBar = findViewById(R.id.searchProgressBar)
        helpContainer = findViewById(R.id.helpContainer)
    }
    
    private fun setupRecyclerView() {
        searchResultsRecyclerView.layoutManager = LinearLayoutManager(this)
        val suggestionsAdapter = AddressSuggestionsAdapter { suggestion ->
            try {
                Log.d(TAG, "=== SUGGESTION SELECTION START ===")
                Log.d(TAG, "Suggestion selected: lat=${suggestion.latitude}, lon=${suggestion.longitude}, name=${suggestion.displayName}")
                Log.d(TAG, "Suggestion data types: lat=${suggestion.latitude.javaClass.simpleName}, lon=${suggestion.longitude.javaClass.simpleName}")
                
                // Return result to MainActivity using explicit Bundle
                val resultIntent = Intent()
                val extras = Bundle()
                
                Log.d(TAG, "Intent and Bundle created")
                
                // Add extras to bundle explicitly
                extras.putDouble("latitude", suggestion.latitude)
                extras.putDouble("longitude", suggestion.longitude)
                extras.putString("displayName", suggestion.displayName)
                
                Log.d(TAG, "Extras added to bundle: lat=${suggestion.latitude}, lon=${suggestion.longitude}, name=${suggestion.displayName}")
                
                // Attach bundle to intent
                resultIntent.putExtras(extras)
                
                Log.d(TAG, "Bundle attached to intent")
                Log.d(TAG, "Intent extras bundle: ${resultIntent.extras}")
                Log.d(TAG, "Bundle keys: ${resultIntent.extras?.keySet()?.joinToString(", ")}")
                
                // Verify the data is in the intent
                val verifyLat = resultIntent.getDoubleExtra("latitude", Double.NaN)
                val verifyLon = resultIntent.getDoubleExtra("longitude", Double.NaN)
                val verifyName = resultIntent.getStringExtra("displayName")
                Log.d(TAG, "Verification - Intent contains: lat=$verifyLat, lon=$verifyLon, name=$verifyName")
                
                setResult(RESULT_OK, resultIntent)
                Log.d(TAG, "Result set successfully, finishing SearchActivity")
                finish()
                Log.d(TAG, "=== SUGGESTION SELECTION END ===")
                
            } catch (e: Exception) {
                Log.e(TAG, "=== ERROR IN SUGGESTION SELECTION ===")
                Log.e(TAG, "Error processing suggestion selection", e)
                Log.e(TAG, "Exception details: message=${e.message}, cause=${e.cause}")
                Log.e(TAG, "Stack trace:", e)
                Toast.makeText(this, "Error processing selection: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        searchResultsRecyclerView.adapter = suggestionsAdapter
    }
    
    private fun setupSearchInput() {
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                try {
                    val query = s?.toString()?.trim() ?: ""
                    if (query.length >= 3) {
                        // Show loading indicator and hide help
                        loadingContainer.visibility = View.VISIBLE
                        resultsContainer.visibility = View.GONE
                        helpContainer.visibility = View.GONE
                        
                        // Cancel previous search
                        searchRunnable?.let { searchHandler.removeCallbacks(it) }
                        
                        // Schedule new search
                        searchRunnable = Runnable {
                            searchAddressSuggestions(query)
                        }
                        searchHandler.postDelayed(searchRunnable!!, SEARCH_DELAY_MS)
                    } else {
                        // Show help when no search query
                        loadingContainer.visibility = View.GONE
                        resultsContainer.visibility = View.GONE
                        progressContainer.visibility = View.GONE
                        helpContainer.visibility = View.VISIBLE
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in text change listener", e)
                    // Reset UI state on error
                    loadingContainer.visibility = View.GONE
                    resultsContainer.visibility = View.GONE
                    progressContainer.visibility = View.GONE
                    helpContainer.visibility = View.VISIBLE
                }
            }
        })
    }
    
    private fun setupBackButton() {
        findViewById<View>(R.id.backButton).setOnClickListener {
            finish()
        }
    }
    
    private fun searchAddressSuggestions(query: String) {
        // Additional text trimming and validation
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty() || trimmedQuery.length < 3) {
            loadingContainer.visibility = View.GONE
            progressContainer.visibility = View.GONE
            resultsContainer.visibility = View.GONE
            return
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Show progress container
                withContext(Dispatchers.Main) {
                    loadingContainer.visibility = View.GONE
                    progressContainer.visibility = View.VISIBLE
                    searchProgressBar.progress = 0
                }
                
                val suggestions = getAddressSuggestions(trimmedQuery)
                
                withContext(Dispatchers.Main) {
                    progressContainer.visibility = View.GONE
                    
                    if (suggestions.isNotEmpty()) {
                        addressSuggestions.clear()
                        addressSuggestions.addAll(suggestions)
                        
                        Log.d(TAG, "Search results: ${suggestions.size} suggestions")
                        suggestions.forEachIndexed { index, suggestion ->
                            Log.d(TAG, "Suggestion $index: lat=${suggestion.latitude}, lon=${suggestion.longitude}, name=${suggestion.displayName}")
                        }
                        
                        (searchResultsRecyclerView.adapter as AddressSuggestionsAdapter).updateSuggestions(suggestions)
                        resultsContainer.visibility = View.VISIBLE
                        helpContainer.visibility = View.GONE
                    } else {
                        resultsContainer.visibility = View.GONE
                        helpContainer.visibility = View.VISIBLE
                        Toast.makeText(this@SearchActivity, "No results found for: $trimmedQuery", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error searching for: $trimmedQuery", e)
                withContext(Dispatchers.Main) {
                    loadingContainer.visibility = View.GONE
                    progressContainer.visibility = View.GONE
                    resultsContainer.visibility = View.GONE
                    Toast.makeText(this@SearchActivity, "Search error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    
    private suspend fun getAddressSuggestions(query: String): List<AddressSuggestion> {
        return withContext(Dispatchers.IO) {
            try {
                // Additional validation
                val trimmedQuery = query.trim()
                if (trimmedQuery.isEmpty() || trimmedQuery.length < 3) {
                    return@withContext emptyList()
                }
                
                // Try multiple search strategies for better results
                val allSuggestions = mutableListOf<AddressSuggestion>()
                
                // Strategy 1: Exact search with detailed parameters
                val exactResults = searchWithStrategy(trimmedQuery, "exact")
                allSuggestions.addAll(exactResults)
                
                // Strategy 2: Partial match search
                if (trimmedQuery.length >= 4) {
                    val partialResults = searchWithStrategy(trimmedQuery, "partial")
                    allSuggestions.addAll(partialResults)
                }
                
                // Strategy 3: Fuzzy search for typos/variations
                if (trimmedQuery.length >= 3) {
                    val fuzzyResults = searchWithStrategy(trimmedQuery, "fuzzy")
                    allSuggestions.addAll(fuzzyResults)
                }
                
                // Strategy 4: Search with common place types
                val placeResults = searchWithPlaceTypes(trimmedQuery)
                allSuggestions.addAll(placeResults)
                
                // Remove duplicates and rank results
                val uniqueSuggestions = removeDuplicates(allSuggestions)
                val rankedSuggestions = rankSearchResults(uniqueSuggestions, trimmedQuery)
                
                // Return top 20 best results (more space available)
                rankedSuggestions.take(20)
                
            } catch (e: Exception) {
                Log.e(TAG, "Error getting address suggestions for: $query", e)
                emptyList()
            }
        }
    }
    
    private suspend fun searchWithStrategy(query: String, strategy: String): List<AddressSuggestion> {
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                var urlString = ""
                
                when (strategy) {
                    "exact" -> {
                        urlString = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&countrycodes=in&format=json&limit=10&addressdetails=1&extratags=1&namedetails=1&viewbox=68.0,6.0,97.0,37.0&bounded=1&dedupe=1"
                    }
                    "partial" -> {
                        urlString = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&countrycodes=in&format=json&limit=8&addressdetails=1&extratags=1&namedetails=1&viewbox=68.0,6.0,97.0,37.0&bounded=1&dedupe=1&polygon=1"
                    }
                    "fuzzy" -> {
                        urlString = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&countrycodes=in&format=json&limit=6&addressdetails=1&extratags=1&namedetails=1&viewbox=68.0,6.0,97.0,37.0&bounded=1&dedupe=1&polygon=1"
                    }
                }
                
                val url = URL(urlString)
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.setRequestProperty("User-Agent", "GPSMapper/1.0")
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                
                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_OK) {
                    val reader = BufferedReader(InputStreamReader(connection.inputStream))
                    val response = StringBuilder()
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        response.append(line)
                    }
                    reader.close()
                    
                    val jsonArray = JSONArray(response.toString())
                    val suggestions = mutableListOf<AddressSuggestion>()
                    
                    for (i in 0 until jsonArray.length()) {
                        val result = jsonArray.getJSONObject(i)
                        val lat = result.getDouble("lat")
                        val lon = result.getDouble("lon")
                        val type = result.optString("type", "unknown")
                        val importance = result.optDouble("importance", 0.0)
                        
                        val betterDisplayName = formatAddressForDisplay(result)
                        suggestions.add(AddressSuggestion(lat, lon, betterDisplayName, type, importance))
                    }
                    
                    suggestions
                } else {
                    emptyList()
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error in $strategy search", e)
                emptyList()
            }
        }
    }
    
    private suspend fun searchWithPlaceTypes(query: String): List<AddressSuggestion> {
        return withContext(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val placeTypes = listOf("restaurant", "hotel", "hospital", "school", "college", "university", "mall", "market", "park", "station", "airport")
                val allResults = mutableListOf<AddressSuggestion>()
                
                for (placeType in placeTypes) {
                    if (query.contains(placeType, ignoreCase = true) || placeType.contains(query, ignoreCase = true)) {
                        val urlString = "https://nominatim.openstreetmap.org/search?q=$encodedQuery+$placeType&countrycodes=in&format=json&limit=4&addressdetails=1&extratags=1&namedetails=1&viewbox=68.0,6.0,97.0,37.0&bounded=1&dedupe=1"
                        
                        val url = URL(urlString)
                        val connection = url.openConnection() as HttpURLConnection
                        connection.requestMethod = "GET"
                        connection.setRequestProperty("User-Agent", "GPSMapper/1.0")
                        connection.connectTimeout = 8000
                        connection.readTimeout = 8000
                        
                        val responseCode = connection.responseCode
                        if (responseCode == HttpURLConnection.HTTP_OK) {
                            val reader = BufferedReader(InputStreamReader(connection.inputStream))
                            val response = StringBuilder()
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                response.append(line)
                            }
                            reader.close()
                            
                            val jsonArray = JSONArray(response.toString())
                            for (i in 0 until jsonArray.length()) {
                                                            val result = jsonArray.getJSONObject(i)
                            val lat = result.getDouble("lat")
                            val lon = result.getDouble("lon")
                            val type = result.optString("type", "unknown")
                            val importance = result.optDouble("importance", 0.0)
                            
                            val betterDisplayName = formatAddressForDisplay(result)
                            allResults.add(AddressSuggestion(lat, lon, betterDisplayName, type, importance))
                            }
                        }
                        
                        delay(100)
                    }
                }
                
                allResults
                
            } catch (e: Exception) {
                Log.e(TAG, "Error in place type search", e)
                emptyList()
            }
        }
    }
    
    private fun removeDuplicates(suggestions: List<AddressSuggestion>): List<AddressSuggestion> {
        val seen = mutableSetOf<String>()
        return suggestions.filter { suggestion ->
            val key = "${suggestion.latitude},${suggestion.longitude}"
            if (seen.contains(key)) {
                false
            } else {
                seen.add(key)
                true
            }
        }
    }
    
    private fun rankSearchResults(suggestions: List<AddressSuggestion>, query: String): List<AddressSuggestion> {
        return suggestions.sortedByDescending { suggestion ->
            var score = 0.0
            
            score += suggestion.importance * 10
            
            if (suggestion.displayName.contains(query, ignoreCase = true)) {
                score += 100
            }
            
            if (suggestion.displayName.startsWith(query, ignoreCase = true)) {
                score += 50
            }
            
            when (suggestion.type.lowercase()) {
                "restaurant", "hotel", "mall", "market" -> score += 20
                "hospital", "school", "college", "university" -> score += 15
                "park", "station", "airport" -> score += 10
                else -> score += 5
            }
            
            if (suggestion.displayName.length < 50) {
                score += 5
            }
            
            score
        }
    }
    
    private fun formatAddressForDisplay(result: JSONObject): String {
        try {
            val address = result.optJSONObject("address")
            if (address != null) {
                val parts = mutableListOf<String>()
                
                val houseNumber = address.optString("house_number", "")
                val road = address.optString("road", "")
                val suburb = address.optString("suburb", "")
                val city = address.optString("city", "")
                val state = address.optString("state", "")
                val postcode = address.optString("postcode", "")
                
                if (houseNumber.isNotEmpty() && road.isNotEmpty()) {
                    parts.add("$houseNumber $road")
                } else if (road.isNotEmpty()) {
                    parts.add(road)
                }
                
                if (suburb.isNotEmpty()) parts.add(suburb)
                if (city.isNotEmpty()) parts.add(city)
                if (state.isNotEmpty()) parts.add(state)
                if (postcode.isNotEmpty()) parts.add(postcode)
                
                if (parts.isNotEmpty()) {
                    return parts.joinToString(", ")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error formatting address", e)
        }
        
        return result.getString("display_name")
    }
}
