package id.concertx.app

import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import id.concertx.app.databinding.ActivitySearchBinding

class SearchActivity : ConcertActivity() {
    private lateinit var binding: ActivitySearchBinding
    private val results = ConcertAdapter {
        hideKeyboard()
        DetailActivity.open(this, it.id)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (requireAccount() == null) return
        binding = ActivitySearchBinding.inflate(layoutInflater)
        showContent(binding.root)
        binding.back.root.setOnClickListener { finish() }
        binding.results.layoutManager = LinearLayoutManager(this)
        binding.results.adapter = results
        binding.query.doAfterTextChanged { search() }
        binding.query.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) search()
    }

    private fun search() {
        val matches = database.concerts(binding.query.text.toString().trim())
        binding.empty.isVisible = matches.isEmpty()
        results.submitList(matches)
    }
}
