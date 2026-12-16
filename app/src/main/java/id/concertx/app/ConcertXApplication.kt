package id.concertx.app

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import com.android.volley.toolbox.Volley

class ConcertXApplication : Application() {
    val database by lazy { ConcertDatabase(this) }
    val catalog by lazy { ConcertCatalog(database, Volley.newRequestQueue(this)) }
    val otp by lazy { OtpService(AndroidSmsSender(this)) }
    private val session by lazy { getSharedPreferences("session", Context.MODE_PRIVATE) }

    fun signedInAccount(): Account? {
        val userId = session.getLong("user_id", 0)
        return if (userId == 0L) null else database.account(userId)
    }

    fun signIn(account: Account) {
        session.edit { putLong("user_id", account.id) }
        otp.clear()
    }

    fun signOut() {
        session.edit { remove("user_id") }
        otp.clear()
    }
}
