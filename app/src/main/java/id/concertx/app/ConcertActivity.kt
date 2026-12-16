package id.concertx.app

import android.content.Intent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import kotlin.math.max

abstract class ConcertActivity : AppCompatActivity() {
    protected val concertApp: ConcertXApplication get() = application as ConcertXApplication
    protected val database: ConcertDatabase get() = concertApp.database

    protected fun showContent(root: View) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(root)
        WindowCompat.getInsetsController(window, root).isAppearanceLightNavigationBars = true
        val start = root.paddingLeft
        val top = root.paddingTop
        val end = root.paddingRight
        val bottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(
                left = start + bars.left,
                top = top + bars.top,
                right = end + bars.right,
                bottom = bottom + max(bars.bottom, keyboard.bottom),
            )
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)
    }

    protected fun goToScreen(activity: Class<out AppCompatActivity>, clearTask: Boolean = false) {
        val intent = Intent(this, activity)
        if (clearTask) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
    }

    protected fun showToast(@StringRes message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    protected fun hideKeyboard() {
        currentFocus?.let { view ->
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
            view.clearFocus()
        }
    }

    protected fun requireAccount(): Account? {
        val account = concertApp.signedInAccount()
        if (account == null) goToScreen(AuthActivity::class.java, clearTask = true)
        return account
    }
}
