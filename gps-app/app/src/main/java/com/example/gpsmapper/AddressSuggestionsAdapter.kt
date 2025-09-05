package com.example.gpsmapper

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView


data class AddressSuggestion(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    val type: String,
    val importance: Double = 0.0
)

// RecyclerView Adapter for Address Suggestions
class AddressSuggestionsAdapter(
    private val onItemClick: (AddressSuggestion) -> Unit
) : RecyclerView.Adapter<AddressSuggestionsAdapter.ViewHolder>() {
    
    private var suggestions = listOf<AddressSuggestion>()
    
    fun updateSuggestions(newSuggestions: List<AddressSuggestion>) {
        suggestions = newSuggestions
        notifyDataSetChanged()
    }
    
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_address_suggestion, parent, false)
        return ViewHolder(view)
    }
    
    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val suggestion = suggestions[position]
        holder.bind(suggestion)
        holder.itemView.setOnClickListener { onItemClick(suggestion) }
    }
    
    override fun getItemCount() = suggestions.size
    
    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val addressTitle: TextView = itemView.findViewById(R.id.addressTitle)
        private val addressSubtitle: TextView = itemView.findViewById(R.id.addressSubtitle)
        private val addressType: TextView = itemView.findViewById(R.id.addressType)
        
        fun bind(suggestion: AddressSuggestion) {
            // Split display name into title and subtitle
            val parts = suggestion.displayName.split(", ")
            if (parts.size >= 2) {
                addressTitle.text = parts.take(2).joinToString(", ")
                addressSubtitle.text = parts.drop(2).joinToString(", ")
            } else {
                addressTitle.text = suggestion.displayName
                addressSubtitle.text = ""
            }
            
            // Set type badge
            addressType.text = suggestion.type.replaceFirstChar { it.uppercase() }
            
            // Color code based on type
            when (suggestion.type.lowercase()) {
                "restaurant", "hotel", "mall", "market" -> {
                    addressType.setBackgroundColor(0xFF4CAF50.toInt()) // Green
                    addressType.setTextColor(0xFFFFFFFF.toInt())
                }
                "hospital", "school", "college", "university" -> {
                    addressType.setBackgroundColor(0xFF2196F3.toInt()) // Blue
                    addressType.setTextColor(0xFFFFFFFF.toInt())
                }
                "park", "station", "airport" -> {
                    addressType.setBackgroundColor(0xFFFF9800.toInt()) // Orange
                    addressType.setTextColor(0xFFFFFFFF.toInt())
                }
                else -> {
                    addressType.setBackgroundColor(0xFF9E9E9E.toInt()) // Gray
                    addressType.setTextColor(0xFFFFFFFF.toInt())
                }
            }
        }
    }
}
