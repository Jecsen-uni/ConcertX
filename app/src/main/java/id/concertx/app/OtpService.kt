package id.concertx.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.telephony.SmsManager
import android.widget.Toast
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

internal fun interface SmsSender {
    fun send(phone: String, code: String)
}

class OtpService internal constructor(
    internal var sender: SmsSender,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val random = SecureRandom()
    private var challenge: Challenge? = null
    val pendingAccount: Account? get() = challenge?.account
    val resendsRemaining: Int get() = MAX_RESENDS - (challenge?.resends ?: MAX_RESENDS)
    val cooldownMillis: Long get() = ((challenge?.resendAt ?: 0L) - clock()).coerceAtLeast(0L)

    fun start(account: Account) {
        issue(account, 0)
    }

    fun resend(): Boolean {
        val previous = challenge ?: return false
        if (resendsRemaining == 0 || cooldownMillis > 0) return false
        issue(previous.account, previous.resends + 1)
        return true
    }

    fun verify(input: String): Verification {
        val current = challenge ?: return Verification.EXPIRED
        if (clock() >= current.expiresAt) return Verification.EXPIRED
        return if (input == current.code) Verification.ACCEPTED else Verification.INCORRECT
    }

    fun clear() {
        challenge = null
    }

    private fun issue(account: Account, resends: Int) {
        var code: String
        do {
            code = (100_000 + random.nextInt(900_000)).toString()
        } while (code == challenge?.code)
        sender.send(account.phone, code)
        val sentAt = clock()
        challenge = Challenge(account, code, sentAt + EXPIRY_MS, if (resends == 0) sentAt else sentAt + COOLDOWN_MS, resends)
    }

    enum class Verification { ACCEPTED, INCORRECT, EXPIRED }

    private data class Challenge(
        val account: Account,
        val code: String,
        val expiresAt: Long,
        val resendAt: Long,
        val resends: Int,
    )

    private companion object {
        const val EXPIRY_MS = 180_000L
        const val COOLDOWN_MS = 30_000L
        const val MAX_RESENDS = 3
    }
}

internal class AndroidSmsSender(private val context: Context) : SmsSender {
    @Suppress("DEPRECATION")
    override fun send(phone: String, code: String) {
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        } ?: error("SMS service is unavailable")

        val status = PendingIntent.getBroadcast(
            context,
            nextRequest.incrementAndGet(),
            Intent(context, SmsStatusReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
        )
        manager.sendTextMessage(phone, null, context.getString(R.string.sms_body, code), status, null)
    }

    private companion object {
        val nextRequest = AtomicInteger()
    }
}

class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (resultCode != Activity.RESULT_OK) {
            Toast.makeText(context, R.string.sms_delivery_error, Toast.LENGTH_LONG).show()
        }
    }
}
