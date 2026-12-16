package id.concertx.app

data class Account(
    val id: Long,
    val username: String,
    val email: String,
    val phone: String,
)

data class Concert(
    val id: Long,
    val title: String,
    val artist: String,
    val venue: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val date: String,
    val price: Int,
    val image: String,
    val description: String,
    val stock: Int,
)

data class TicketPurchase(val id: Long, val concert: Concert, val quantity: Int)

enum class TicketResult {
    SAVED, INVALID_QUANTITY, INSUFFICIENT_STOCK, NOT_FOUND
}
