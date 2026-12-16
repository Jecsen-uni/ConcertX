package id.concertx.app

import android.widget.ImageView
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun ImageView.showPoster(concert: Concert) {
    val resource = when (concert.image) {
        "lany" -> R.drawable.lany
        "niki" -> R.drawable.niki
        "tulus" -> R.drawable.tulus
        else -> R.drawable.ic_concertx
    }
    setImageResource(resource)
    contentDescription = context.getString(R.string.poster_description, concert.title)
}

internal fun Concert.displayDate(): String =
    runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)) }
        .getOrDefault(date)

internal fun Concert.displayPrice(): String =
    "Rp " + NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(price)
