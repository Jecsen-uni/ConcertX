package id.concertx.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import id.concertx.app.databinding.ActivityDetailBinding

class DetailActivity : ConcertActivity() {
    private lateinit var binding: ActivityDetailBinding
    private lateinit var account: Account
    private lateinit var concert: Concert
    private var mapStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        account = requireAccount() ?: return
        val requested = database.concert(intent.getLongExtra(CONCERT_ID, -1))
        if (requested == null) {
            showToast(R.string.concert_missing)
            finish()
            return
        }
        concert = requested
        binding = ActivityDetailBinding.inflate(layoutInflater)
        showContent(binding.root)
        binding.back.root.setOnClickListener { finish() }
        binding.poster.showPoster(concert)
        binding.concertTitle.text = concert.title
        binding.venue.text = getString(R.string.concert_location, concert.venue, concert.city)
        binding.date.text = concert.displayDate()
        binding.description.text = concert.description
        binding.price.text = getString(R.string.price_per_ticket, concert.displayPrice())
        binding.coordinates.text = getString(R.string.venue_coordinates, concert.venue, concert.latitude, concert.longitude)
        binding.openInGoogleMaps.setOnClickListener { openVenueInMaps() }
        binding.quantity.doAfterTextChanged { updateBuyButton() }
        binding.buy.setOnClickListener { buy() }
        showStock()
        setupMap(savedInstanceState?.getBundle(MAP_STATE))
    }

    override fun onStart() {
        super.onStart()
        if (mapStarted) binding.venueMap.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (mapStarted) binding.venueMap.onResume()
    }

    override fun onPause() {
        if (mapStarted) binding.venueMap.onPause()
        super.onPause()
    }

    override fun onStop() {
        if (mapStarted) binding.venueMap.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        if (mapStarted) binding.venueMap.onDestroy()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (mapStarted) binding.venueMap.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (mapStarted) outState.putBundle(MAP_STATE, Bundle().also(binding.venueMap::onSaveInstanceState))
        super.onSaveInstanceState(outState)
    }

    private fun setupMap(state: Bundle?) {
        if (!BuildConfig.HAS_MAPS_KEY) return

        val availability = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this)
        if (availability != ConnectionResult.SUCCESS) {
            binding.mapMessage.isVisible = true
            return
        }

        binding.venueMap.isVisible = true
        binding.venueMap.onCreate(state)
        mapStarted = true
        binding.venueMap.getMapAsync { map ->
            val position = LatLng(concert.latitude, concert.longitude)
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(position, 15f))
            map.addMarker(MarkerOptions().position(position).title(concert.venue))?.showInfoWindow()
        }
    }

    private fun openVenueInMaps() {
        val mapUrl = Uri.parse("https://www.google.com/maps/search/").buildUpon()
            .appendQueryParameter("api", "1")
            .appendQueryParameter("query", "${concert.latitude},${concert.longitude}")
            .build()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, mapUrl))
        } catch (_: ActivityNotFoundException) {
            showToast(R.string.open_in_google_maps_error)
        }
    }

    private fun buy() {
        val value = binding.quantity.text.toString()
        val quantity = value.toIntOrNull()
        when {
            value.isEmpty() -> showToast(R.string.quantity_required)
            quantity == null || quantity <= 0 -> showToast(R.string.quantity_invalid)
            quantity > concert.stock -> showToast(R.string.quantity_stock)
            else -> {
                val result = runCatching { database.buy(account.id, concert.id, quantity) }.getOrNull()
                when (result) {
                    TicketResult.SAVED -> {
                        binding.quantity.text.clear()
                        hideKeyboard()
                        showToast(R.string.purchase_success)
                    }
                    TicketResult.INSUFFICIENT_STOCK -> showToast(R.string.quantity_stock)
                    TicketResult.INVALID_QUANTITY -> showToast(R.string.quantity_invalid)
                    else -> showToast(R.string.purchase_error)
                }
                concert = database.concert(concert.id) ?: concert
                showStock()
            }
        }
    }

    private fun showStock() {
        binding.quantity.isEnabled = concert.stock > 0
        binding.stock.text = if (concert.stock == 0) {
            getString(R.string.sold_out)
        } else {
            resources.getQuantityString(R.plurals.stock, concert.stock, concert.stock)
        }
        updateBuyButton()
    }

    private fun updateBuyButton() {
        val quantity = binding.quantity.text.toString().toIntOrNull()
        binding.buy.isEnabled = quantity != null && quantity in 1..concert.stock
    }

    companion object {
        private const val CONCERT_ID = "concert_id"
        private const val MAP_STATE = "venue_map_state"

        fun open(context: Context, concertId: Long) {
            context.startActivity(Intent(context, DetailActivity::class.java).putExtra(CONCERT_ID, concertId))
        }
    }
}
