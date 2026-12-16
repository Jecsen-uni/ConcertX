package id.concertx.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.concertx.app.databinding.ItemConcertBinding

class ConcertAdapter(private val selected: (Concert) -> Unit) :
    ListAdapter<Concert, ConcertAdapter.ConcertHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ConcertHolder =
        ConcertHolder(ItemConcertBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ConcertHolder, position: Int) = holder.bind(getItem(position))

    inner class ConcertHolder(private val binding: ItemConcertBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(concert: Concert) {
            val context = binding.root.context
            binding.poster.showPoster(concert)
            binding.concertTitle.text = concert.title
            binding.venue.text = concert.venue
            binding.date.text = context.getString(R.string.date_metadata, concert.city, concert.displayDate())
            binding.root.setOnClickListener { selected(concert) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Concert>() {
        override fun areItemsTheSame(oldItem: Concert, newItem: Concert) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Concert, newItem: Concert) = oldItem == newItem
    }
}
