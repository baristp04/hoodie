package com.hoodie.app.ui.detail

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.hoodie.app.databinding.ItemReviewBinding

/**
 * Mekan detayındaki yorum listesi için RecyclerView adapter taslağı.
 * Her satır item_review.xml düzenini kullanır.
 *
 * TODO: Yorum DTO'su tanımlanınca:
 *  - ListAdapter<ReviewDto, ViewHolder>(DiffUtil.ItemCallback) yapısına geçir,
 *  - onBindViewHolder'da yazar, yorum ve puanı bağla.
 */
class ReviewAdapter : RecyclerView.Adapter<ReviewAdapter.ViewHolder>() {

    /** Tek bir satırın görünümlerini tutar (her seferinde findViewById yapmamak için). */
    class ViewHolder(val binding: ItemReviewBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemReviewBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        // TODO: position'daki yorumu holder.binding içindeki görünümlere yaz.
    }

    // TODO: Veri listesinin boyutunu döndür.
    override fun getItemCount(): Int = 0
}
