package id.concertx.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.EditorInfo
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import id.concertx.app.databinding.ActivityAuthBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AuthActivity : ConcertActivity() {
    private enum class Page { LOGIN, REGISTER, OTP }

    private lateinit var binding: ActivityAuthBinding
    private var page = Page.LOGIN
    private var pendingUserId = 0L
    private val otp: OtpService get() = concertApp.otp
    private val handler = Handler(Looper.getMainLooper())
    private val refreshTimer = Runnable { updateResend() }
    private val smsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val account = database.account(pendingUserId)
        pendingUserId = 0L
        if (granted && account != null) startVerification(account) else showToast(R.string.sms_permission)
        binding.submit.isEnabled = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (concertApp.signedInAccount() != null) {
            goToScreen(HomeActivity::class.java, clearTask = true)
            return
        }

        binding = ActivityAuthBinding.inflate(layoutInflater)
        showContent(binding.root)
        pendingUserId = savedInstanceState?.getLong("pending_user_id") ?: 0L
        val restored = savedInstanceState?.getString("auth_page")?.let(Page::valueOf) ?: Page.LOGIN
        showPage(if (restored == Page.OTP && otp.pendingAccount == null) Page.LOGIN else restored)
        binding.submit.setOnClickListener {
            when (page) {
                Page.LOGIN -> login()
                Page.REGISTER -> register()
                Page.OTP -> verify()
            }
        }
        binding.switchPage.setOnClickListener {
            hideKeyboard()
            if (page == Page.LOGIN) showPage(Page.REGISTER) else returnToLogin()
        }
        binding.resend.setOnClickListener {
            if (runCatching { otp.resend() }.getOrElse {
                    showToast(R.string.sms_send_error)
                    false
                }
            ) {
                binding.otpCode.text.clear()
                showToast(R.string.resend_sent)
            }
            updateResend()
        }
        listOf(binding.password, binding.phone, binding.otpCode).forEach { field ->
            field.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE && binding.submit.isEnabled) {
                    binding.submit.performClick()
                    true
                } else {
                    false
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (page == Page.LOGIN) finish() else returnToLogin()
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("auth_page", page.name)
        outState.putLong("pending_user_id", pendingUserId)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized && page == Page.OTP) updateResend()
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTimer)
        super.onPause()
    }

    private fun showPage(next: Page) {
        page = next
        val registering = next == Page.REGISTER
        val verifying = next == Page.OTP
        binding.username.isVisible = !verifying
        binding.password.isVisible = !verifying
        binding.password.imeOptions = if (registering) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_DONE
        binding.email.isVisible = registering
        binding.phone.isVisible = registering
        binding.otpCode.isVisible = verifying
        binding.resend.isVisible = verifying
        binding.submit.isEnabled = pendingUserId == 0L
        binding.switchPage.isEnabled = true

        when (next) {
            Page.LOGIN -> {
                binding.title.setText(R.string.login_title)
                binding.intro.setText(R.string.login_intro)
                binding.submit.setText(R.string.login)
                binding.switchPage.setText(R.string.open_register)
            }
            Page.REGISTER -> {
                binding.title.setText(R.string.register_title)
                binding.intro.setText(R.string.register_intro)
                binding.submit.setText(R.string.register)
                binding.switchPage.setText(R.string.open_login)
            }
            Page.OTP -> {
                binding.title.setText(R.string.otp_title)
                binding.intro.text = getString(R.string.otp_intro, otp.pendingAccount?.phone.orEmpty().takeLast(4))
                binding.submit.setText(R.string.verify)
                binding.switchPage.setText(R.string.back_to_login)
                updateResend()
            }
        }
        binding.root.scrollTo(0, 0)
    }

    private fun register() {
        val username = binding.username.text.toString().trim()
        val password = binding.password.text.toString()
        val email = binding.email.text.toString().trim()
        val phone = binding.phone.text.toString().trim()
        val validation = when {
            username.isBlank() || password.isBlank() || email.isBlank() || phone.isBlank() -> R.string.all_fields_required
            password.length < 5 -> R.string.password_short
            !EMAIL_PATTERN.matches(email) -> R.string.email_invalid
            !PHONE_PATTERN.matches(phone) -> R.string.phone_invalid
            else -> null
        }
        if (validation != null) {
            showToast(validation)
            return
        }
        runAccountRequest {
            val result = withContext(Dispatchers.IO) {
                runCatching { database.register(username, email, phone, password) }
            }
            result.onSuccess { created ->
                if (created) {
                    binding.email.text.clear()
                    binding.phone.text.clear()
                    returnToLogin()
                    showToast(R.string.account_created)
                } else {
                    showToast(R.string.username_taken)
                }
            }.onFailure { showToast(R.string.account_error) }
        }
    }

    private fun login() {
        val username = binding.username.text.toString().trim()
        val password = binding.password.text.toString()
        if (username.isBlank()) {
            showToast(R.string.username_required)
            return
        }
        if (password.isBlank()) {
            showToast(R.string.password_required)
            return
        }

        runAccountRequest {
            val result = withContext(Dispatchers.IO) {
                runCatching { database.authenticate(username, password) }
            }
            result.onSuccess { account ->
                when {
                    account == null -> showToast(R.string.credentials_invalid)
                    ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) ==
                        PackageManager.PERMISSION_GRANTED -> startVerification(account)
                    else -> {
                        pendingUserId = account.id
                        smsPermission.launch(Manifest.permission.SEND_SMS)
                    }
                }
            }.onFailure { showToast(R.string.account_error) }
        }
    }

    private fun runAccountRequest(action: suspend () -> Unit) {
        binding.submit.isEnabled = false
        binding.switchPage.isEnabled = false
        hideKeyboard()
        lifecycleScope.launch {
            try {
                action()
            } finally {
                binding.submit.isEnabled = pendingUserId == 0L
                binding.switchPage.isEnabled = true
            }
        }
    }

    private fun startVerification(account: Account) {
        if (runCatching { otp.start(account) }.isFailure) {
            showToast(R.string.sms_send_error)
            return
        }
        binding.password.text.clear()
        binding.otpCode.text.clear()
        showPage(Page.OTP)
    }

    private fun verify() {
        val code = binding.otpCode.text.toString()
        if (code.isEmpty()) {
            showToast(R.string.otp_required)
            return
        }
        when (otp.verify(code)) {
            OtpService.Verification.EXPIRED -> showToast(R.string.otp_expired)
            OtpService.Verification.INCORRECT -> showToast(R.string.otp_wrong)
            OtpService.Verification.ACCEPTED -> {
                val account = otp.pendingAccount ?: return
                concertApp.signIn(account)
                hideKeyboard()
                goToScreen(HomeActivity::class.java, clearTask = true)
            }
        }
    }

    private fun updateResend() {
        handler.removeCallbacks(refreshTimer)
        if (page != Page.OTP) return

        val seconds = (otp.cooldownMillis + 999) / 1_000
        binding.resend.isEnabled = otp.resendsRemaining > 0 && seconds == 0L
        binding.resend.alpha = if (binding.resend.isEnabled) 1f else 0.65f
        when {
            otp.resendsRemaining == 0 -> binding.resend.setText(R.string.resend_limit)
            seconds > 0 -> {
                binding.resend.text = getString(R.string.resend_timer, seconds)
                handler.postDelayed(refreshTimer, 250)
            }
            else -> binding.resend.setText(R.string.resend_code)
        }
    }

    private fun returnToLogin() {
        hideKeyboard()
        handler.removeCallbacks(refreshTimer)
        pendingUserId = 0L
        otp.clear()
        binding.password.text.clear()
        binding.otpCode.text.clear()
        showPage(Page.LOGIN)
    }

    private companion object {
        val EMAIL_PATTERN = Regex("""[^\s@]+@[^\s@.]+(?:\.[^\s@.]+)+""")
        val PHONE_PATTERN = Regex("[0-9]{10,13}")
    }
}
