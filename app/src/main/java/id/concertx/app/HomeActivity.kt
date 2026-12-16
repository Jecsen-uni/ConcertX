package id.concertx.app

import android.os.Bundle
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.SimpleItemAnimator
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import id.concertx.app.databinding.ActivityHomeBinding

class HomeActivity : ConcertActivity() {
    private enum class CatalogState { INITIAL, REFRESHING, READY, FAILED }

    private lateinit var binding: ActivityHomeBinding
    private lateinit var account: Account
    private val concerts = ConcertAdapter { DetailActivity.open(this, it.id) }
    private val purchases = PurchaseAdapter(::updatePurchase, ::confirmDelete)
    private var catalogState = CatalogState.INITIAL
    private val catalogTag = Any()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        account = requireAccount() ?: return
        binding = ActivityHomeBinding.inflate(layoutInflater)
        showContent(binding.root)
        binding.items.layoutManager = LinearLayoutManager(this)
        (binding.items.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        binding.searchIcon.setOnClickListener { goToScreen(SearchActivity::class.java) }
        binding.retry.setOnClickListener { refreshCatalog() }
        binding.logout.setOnClickListener { confirmLogout() }
        binding.navigation.setOnItemSelectedListener { item ->
            hideKeyboard()
            showSection(item.itemId)
            true
        }
        binding.profileUsername.text = account.username
        binding.profileEmail.text = account.email
        binding.profilePhone.text = account.phone
        refreshCatalog()
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) showSection(binding.navigation.selectedItemId)
    }

    override fun onDestroy() {
        if (::binding.isInitialized) concertApp.catalog.cancel(catalogTag)
        super.onDestroy()
    }

    private fun refreshCatalog() {
        catalogState = CatalogState.REFRESHING
        showSection(binding.navigation.selectedItemId)
        concertApp.catalog.refresh(catalogTag) { success ->
            catalogState = if (success) CatalogState.READY else CatalogState.FAILED
            if (binding.navigation.selectedItemId == R.id.nav_home) showSection(R.id.nav_home)
        }
    }

    private fun showSection(itemId: Int) {
        val discover = itemId == R.id.nav_home
        val profile = itemId == R.id.nav_profile
        binding.searchIcon.isVisible = discover
        binding.items.isVisible = !profile
        binding.profilePanel.isVisible = profile
        binding.retry.isVisible = false
        when (itemId) {
            R.id.nav_home -> {
                binding.sectionTitle.setText(R.string.discover_title)
                val list = database.concerts()
                if (binding.items.adapter !== concerts) binding.items.adapter = concerts
                concerts.submitList(list)
                val status = when (catalogState) {
                    CatalogState.FAILED -> if (list.isEmpty()) R.string.catalog_error else R.string.catalog_cached
                    CatalogState.INITIAL, CatalogState.REFRESHING ->
                        if (list.isEmpty()) R.string.catalog_loading else null
                    CatalogState.READY -> if (list.isEmpty()) R.string.catalog_empty else null
                }
                showStatus(status)
                binding.retry.isVisible = catalogState == CatalogState.FAILED
            }
            R.id.nav_transactions -> {
                binding.sectionTitle.setText(R.string.transactions_title)
                val list = database.purchases(account.id)
                if (binding.items.adapter !== purchases) binding.items.adapter = purchases
                purchases.submitList(list)
                showStatus(if (list.isEmpty()) R.string.tickets_empty else null)
            }
            R.id.nav_profile -> {
                binding.sectionTitle.setText(R.string.profile_title)
                showStatus(null)
            }
        }
    }

    private fun showStatus(message: Int?) {
        binding.statusPanel.isVisible = message != null
        if (message != null) binding.statusText.setText(message)
    }

    private fun updatePurchase(purchase: TicketPurchase, quantity: Int): Int? {
        val result = runCatching { database.updatePurchase(account.id, purchase.id, quantity) }.getOrNull()
        return when (result) {
            TicketResult.SAVED -> {
                hideKeyboard()
                showSection(R.id.nav_transactions)
                showToast(R.string.transaction_updated)
                null
            }
            TicketResult.INSUFFICIENT_STOCK -> R.string.quantity_stock
            TicketResult.INVALID_QUANTITY -> R.string.quantity_invalid
            else -> R.string.purchase_error
        }
    }

    private fun confirmDelete(purchase: TicketPurchase) {
        hideKeyboard()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setMessage(R.string.delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                val result = runCatching { database.deletePurchase(account.id, purchase.id) }.getOrNull()
                showToast(if (result == TicketResult.SAVED) R.string.transaction_deleted else R.string.purchase_error)
                showSection(R.id.nav_transactions)
            }
            .show()
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.logout_title)
            .setMessage(R.string.logout_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.logout) { _, _ ->
                concertApp.signOut()
                goToScreen(AuthActivity::class.java, clearTask = true)
            }
            .show()
    }
}
