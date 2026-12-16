package id.concertx.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class ConcertDatabase(context: Context, name: String = "concertx.db") :
    SQLiteOpenHelper(context, name, null, 1) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE Users (
                UserID INTEGER PRIMARY KEY AUTOINCREMENT,
                Email TEXT NOT NULL,
                Username TEXT NOT NULL COLLATE NOCASE UNIQUE,
                PhoneNumber TEXT NOT NULL,
                Password TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE Concerts (
                ConcertID INTEGER PRIMARY KEY,
                Title TEXT NOT NULL,
                Artist TEXT NOT NULL,
                Venue TEXT NOT NULL,
                City TEXT NOT NULL,
                Latitude REAL NOT NULL,
                Longitude REAL NOT NULL,
                Date TEXT NOT NULL,
                Price INTEGER NOT NULL CHECK (Price >= 0),
                Image TEXT NOT NULL,
                Description TEXT NOT NULL,
                Stock INTEGER NOT NULL CHECK (Stock >= 0)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE "Transaction" (
                TransactionID INTEGER PRIMARY KEY AUTOINCREMENT,
                UserID INTEGER NOT NULL REFERENCES Users(UserID),
                ConcertID INTEGER NOT NULL REFERENCES Concerts(ConcertID),
                Quantity INTEGER NOT NULL CHECK (Quantity > 0)
            )
            """.trimIndent()
        )
        db.execSQL("""CREATE INDEX TransactionUser ON "Transaction"(UserID)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Missing ConcertX database migration from version $oldVersion to $newVersion")
    }

    fun register(username: String, email: String, phone: String, password: String): Boolean {
        val values = ContentValues().apply {
            put("Username", username)
            put("Email", email)
            put("PhoneNumber", phone)
            put("Password", Passwords.encode(password))
        }
        return writableDatabase.insertWithOnConflict("Users", null, values, CONFLICT_IGNORE) != -1L
    }

    fun authenticate(username: String, password: String): Account? =
        readableDatabase.query(
            "Users", null, "Username = ?", arrayOf(username), null, null, null
        ).use { cursor ->
            if (cursor.moveToFirst() && Passwords.matches(password, cursor.text("Password"))) {
                cursor.account()
            } else {
                null
            }
        }

    fun account(userId: Long): Account? =
        readableDatabase.query(
            "Users", null, "UserID = ?", arrayOf(userId.toString()), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.account() else null }

    fun cacheConcerts(concerts: List<Concert>) = writableDatabase.atomic {
        concerts.forEach { concert ->
            val metadata = ContentValues().apply {
                put("Title", concert.title)
                put("Artist", concert.artist)
                put("Venue", concert.venue)
                put("City", concert.city)
                put("Latitude", concert.latitude)
                put("Longitude", concert.longitude)
                put("Date", concert.date)
                put("Price", concert.price)
                put("Image", concert.image)
                put("Description", concert.description)
            }
            if (update("Concerts", metadata, "ConcertID = ?", arrayOf(concert.id.toString())) == 0) {
                metadata.put("ConcertID", concert.id)
                metadata.put("Stock", concert.stock)
                insertOrThrow("Concerts", null, metadata)
            }
        }
    }

    fun concerts(query: String = ""): List<Concert> =
        readableDatabase.query("Concerts", null, null, null, null, null, "ConcertID").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val concert = cursor.concert()
                    if (concert.title.contains(query, ignoreCase = true) ||
                        concert.artist.contains(query, ignoreCase = true) ||
                        concert.city.contains(query, ignoreCase = true)
                    ) {
                        add(concert)
                    }
                }
            }
        }

    fun concert(id: Long): Concert? = findConcert(readableDatabase, id)

    fun purchases(userId: Long): List<TicketPurchase> =
        readableDatabase.rawQuery(
            """
            SELECT c.*, t.TransactionID, t.Quantity
            FROM "Transaction" AS t
            JOIN Concerts AS c ON c.ConcertID = t.ConcertID
            WHERE t.UserID = ?
            ORDER BY t.TransactionID DESC
            """.trimIndent(),
            arrayOf(userId.toString()),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(TicketPurchase(cursor.long("TransactionID"), cursor.concert(), cursor.int("Quantity")))
                }
            }
        }

    fun buy(userId: Long, concertId: Long, quantity: Int): TicketResult =
        writableDatabase.atomic {
            if (quantity <= 0) return@atomic TicketResult.INVALID_QUANTITY
            val concert = findConcert(this, concertId) ?: return@atomic TicketResult.NOT_FOUND
            if (quantity > concert.stock) return@atomic TicketResult.INSUFFICIENT_STOCK

            insertOrThrow(TICKET_TABLE, null, ContentValues().apply {
                put("UserID", userId)
                put("ConcertID", concertId)
                put("Quantity", quantity)
            })
            setStock(concert.id, concert.stock - quantity)
            TicketResult.SAVED
        }

    fun updatePurchase(userId: Long, purchaseId: Long, quantity: Int): TicketResult =
        writableDatabase.atomic {
            if (quantity <= 0) return@atomic TicketResult.INVALID_QUANTITY
            val purchase = findPurchase(this, userId, purchaseId) ?: return@atomic TicketResult.NOT_FOUND
            val change = quantity - purchase.quantity
            if (change > purchase.concert.stock) return@atomic TicketResult.INSUFFICIENT_STOCK

            val values = ContentValues().apply { put("Quantity", quantity) }
            update(TICKET_TABLE, values, "UserID = ? AND TransactionID = ?", ticketIds(userId, purchaseId))
            setStock(purchase.concert.id, purchase.concert.stock - change)
            TicketResult.SAVED
        }

    fun deletePurchase(userId: Long, purchaseId: Long): TicketResult =
        writableDatabase.atomic {
            val purchase = findPurchase(this, userId, purchaseId) ?: return@atomic TicketResult.NOT_FOUND
            delete(TICKET_TABLE, "UserID = ? AND TransactionID = ?", ticketIds(userId, purchaseId))
            setStock(purchase.concert.id, purchase.concert.stock + purchase.quantity)
            TicketResult.SAVED
        }

    private fun findConcert(db: SQLiteDatabase, id: Long): Concert? =
        db.query("Concerts", null, "ConcertID = ?", arrayOf(id.toString()), null, null, null)
            .use { cursor -> if (cursor.moveToFirst()) cursor.concert() else null }

    private fun findPurchase(db: SQLiteDatabase, userId: Long, purchaseId: Long): TicketPurchase? =
        db.rawQuery(
            """
            SELECT c.*, t.TransactionID, t.Quantity
            FROM "Transaction" AS t
            JOIN Concerts AS c ON c.ConcertID = t.ConcertID
            WHERE t.UserID = ? AND t.TransactionID = ?
            """.trimIndent(),
            ticketIds(userId, purchaseId),
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                TicketPurchase(purchaseId, cursor.concert(), cursor.int("Quantity"))
            } else {
                null
            }
        }

    private fun SQLiteDatabase.setStock(concertId: Long, stock: Int) {
        val values = ContentValues().apply { put("Stock", stock) }
        update("Concerts", values, "ConcertID = ?", arrayOf(concertId.toString()))
    }

    private fun ticketIds(userId: Long, purchaseId: Long) = arrayOf(userId.toString(), purchaseId.toString())

    private fun Cursor.account() = Account(long("UserID"), text("Username"), text("Email"), text("PhoneNumber"))

    private fun Cursor.concert() = Concert(
        long("ConcertID"), text("Title"), text("Artist"), text("Venue"), text("City"),
        getDouble(getColumnIndexOrThrow("Latitude")), getDouble(getColumnIndexOrThrow("Longitude")),
        text("Date"), int("Price"), text("Image"), text("Description"), int("Stock"),
    )

    private fun Cursor.text(column: String): String = getString(getColumnIndexOrThrow(column))
    private fun Cursor.int(column: String): Int = getInt(getColumnIndexOrThrow(column))
    private fun Cursor.long(column: String): Long = getLong(getColumnIndexOrThrow(column))

    private inline fun <T> SQLiteDatabase.atomic(action: SQLiteDatabase.() -> T): T {
        beginTransaction()
        try {
            val result = action()
            setTransactionSuccessful()
            return result
        } finally {
            endTransaction()
        }
    }

    private companion object {
        const val TICKET_TABLE = "\"Transaction\""
    }
}

private object Passwords {
    private val random = SecureRandom()

    fun encode(password: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "${Base64.encodeToString(salt, Base64.NO_WRAP)}:${Base64.encodeToString(hash(password, salt), Base64.NO_WRAP)}"
    }

    fun matches(password: String, encoded: String): Boolean {
        val (salt, expected) = encoded.split(':', limit = 2)
        return MessageDigest.isEqual(
            hash(password, Base64.decode(salt, Base64.NO_WRAP)),
            Base64.decode(expected, Base64.NO_WRAP),
        )
    }

    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
