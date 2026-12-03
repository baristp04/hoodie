package com.hoodie.app.ui.saved

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.hoodie.app.databinding.ItemSavedPlaceBinding

/**
 * Kaydedilen mekanlar listesi için RecyclerView adapter taslağı.
 * Her satır item_saved_place.xml düzenini kullanır.
 *
 * TODO: FavoritePlaceEntity alanları tamamlanınca:
 *  - ListAdapter<FavoritePlaceEntity, ViewHolder>(DiffUtil.ItemCallback) yapısına geçir,
 *  - satıra tıklama için (placeId: Long) -> Unit türünde bir onClick parametresi ekle.
 */
class SavedPlacesAdapter : RecyclerView.Adapter<SavedPlacesAdapter.ViewHolder>() {

    /** Tek bir satırın görünümlerini tutar. */
    class ViewHolder(val binding: ItemSavedPlaceBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSavedPlaceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        // TODO: position'daki mekanın adını ve kategorisini holder.binding'e yaz.
    }

    // TODO: Veri listesinin boyutunu döndür.
    override fun getItemCount(): Int = 0
}
