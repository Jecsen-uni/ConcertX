package id.concertx.app

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import id.concertx.app.databinding.ItemPurchaseBinding

class PurchaseAdapter(
    private val updated: (TicketPurchase, Int) -> Int?,
    private val deleted: (TicketPurchase) -> Unit,
) : ListAdapter<TicketPurchase, PurchaseAdapter.PurchaseHolder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PurchaseHolder =
        PurchaseHolder(ItemPurchaseBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: PurchaseHolder, position: Int) = holder.bind(getItem(position))

    inner class PurchaseHolder(private val binding: ItemPurchaseBinding) : RecyclerView.ViewHolder(binding.root) {
        private var current: TicketPurchase? = null

        init {
            binding.newQuantity.doAfterTextChanged { showError(null) }
            binding.update.setOnClickListener {
                val purchase = current ?: return@setOnClickListener
                val value = binding.newQuantity.text.toString().trim()
                val quantity = value.toIntOrNull()
                when {
                    value.isEmpty() -> showError(R.string.quantity_required)
                    quantity == null || quantity <= 0 -> showError(R.string.quantity_invalid)
                    else -> showError(updated(purchase, quantity))
                }
            }
            binding.delete.setOnClickListener { current?.let(deleted) }
        }

        fun bind(purchase: TicketPurchase) {
            current = purchase
            val context = binding.root.context
            binding.poster.showPoster(purchase.concert)
            binding.concertTitle.text = purchase.concert.title
            binding.venue.text = purchase.concert.venue
            binding.date.text = purchase.concert.displayDate()
            binding.currentQuantity.text = context.getString(R.string.tickets_quantity, purchase.quantity)
            binding.newQuantity.setText(purchase.quantity.toString())
            showError(null)
        }

        private fun showError(message: Int?) {
            binding.quantityError.isVisible = message != null
            binding.quantityError.text = message?.let(binding.root.context::getString)
        }
    }

    private object Diff : DiffUtil.ItemCallback<TicketPurchase>() {
        override fun areItemsTheSame(oldItem: TicketPurchase, newItem: TicketPurchase) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: TicketPurchase, newItem: TicketPurchase) = oldItem == newItem
    }
}
