package id.concertx.app

import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonArrayRequest
import org.json.JSONArray

class ConcertCatalog(private val database: ConcertDatabase, private val queue: RequestQueue) {
    fun refresh(tag: Any, finished: (Boolean) -> Unit) {
        val request = JsonArrayRequest(
            Request.Method.GET,
            API_URL,
            null,
            { response ->
                val saved = runCatching { database.cacheConcerts(parse(response)) }.isSuccess
                finished(saved)
            },
            { finished(false) },
        )
        request.tag = tag
        request.setShouldCache(false)
        request.retryPolicy = DefaultRetryPolicy(7_000, 1, 1f)
        queue.add(request)
    }

    fun cancel(tag: Any) = queue.cancelAll(tag)

    private fun parse(response: JSONArray): List<Concert> =
        List(response.length()) { index ->
            val item = response.getJSONObject(index)
            Concert(
                id = item.getLong("concertId"),
                title = item.getString("title"),
                artist = item.getString("artist"),
                venue = item.getString("venue"),
                city = item.getString("city"),
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude"),
                date = item.getString("date"),
                price = item.getInt("price"),
                image = item.getString("image"),
                description = item.getString("description"),
                stock = item.getInt("stock"),
            )
        }

    private companion object {
        const val API_URL =
            "https://gist.githubusercontent.com/axelkrnwn/31139c9cfee4aca4acee3a36907a8c7e/raw/f4be1d6783d4331363e92b1bc450bf77259ea07c/concertx.json"
    }
}
