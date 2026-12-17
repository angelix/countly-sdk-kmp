// The Countly server of the end-to-end tests, as an administrator sees it: its first-run setup, its apps, and for each
// app the requests the server logged and what it counted from them.
package ly.count.kmp.endtoend

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.basicAuth
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The server at [url], whose API takes [apiKey] for its administrator. */
class CountlyServer private constructor(private val url: String, private val apiKey: String, private val client: HttpClient) {
    /** Creates an app of its own for a test, so that nothing another test sent is in it. */
    suspend fun createApp(name: String): ServerApp {
        val app = read(
            "/i/apps/create",
            "args" to buildJsonObject {
                put("name", name)
                put("type", "mobile")
                put("timezone", "Europe/Athens")
                put("country", "GR")
                put("category", "6")
            }.toString(),
        ).jsonObject
        return ServerApp(this, app.text("_id"), app.text("key"))
    }

    /** What the server's API answers at [path] for [parameters]. */
    internal suspend fun read(path: String, vararg parameters: Pair<String, String>): JsonElement {
        val response = client.get(url + path) {
            parameter("api_key", apiKey)
            parameters.forEach { (name, value) -> parameter(name, value) }
        }
        val body = response.bodyAsText()
        check(response.status.isSuccess()) { "$path answered ${response.status}: $body" }
        return Json.parseToJsonElement(body)
    }

    companion object {
        private const val ADMIN = "end-to-end"
        private const val PASSWORD = "End-to-end-1!"

        /** The server at [url], with the administrator of the tests, whom the first call creates. */
        suspend fun connect(url: String): CountlyServer {
            val client = HttpClient { install(HttpCookies) }
            val apiKey = client.apiKey(url) ?: run {
                client.createAdministrator(url)
                checkNotNull(client.apiKey(url)) { "The server at $url did not take the administrator the tests created" }
            }
            return CountlyServer(url, apiKey, client)
        }

        /** The administrator's API key, or null when the server does not know the administrator. */
        private suspend fun HttpClient.apiKey(url: String): String? {
            val response = get("$url/api-key") { basicAuth(ADMIN, PASSWORD) }
            return if (response.status.isSuccess()) response.bodyAsText() else null
        }

        /** Fills in the form of the server's first-run setup. */
        private suspend fun HttpClient.createAdministrator(url: String) {
            val form = get("$url/setup").bodyAsText()
            val token = checkNotNull(Regex("""name="_csrf"[^>]*value="([^"]+)"|value="([^"]+)"[^>]*name="_csrf"""").find(form)) {
                "The server at $url shows no setup form"
            }.groupValues.drop(1).first { it.isNotEmpty() }
            submitForm(
                "$url/setup",
                parameters {
                    append("full_name", "End to end")
                    append("username", ADMIN)
                    append("email", "end-to-end@example.com")
                    append("password", PASSWORD)
                    append("_csrf", token)
                },
            )
        }
    }
}

/** A request of an app as the server logged it: its [parameters], and the [problems] the server had reading them. */
class LoggedRequest(val parameters: Map<String, String>, val problems: List<String>) {
    /** The parameter [name], which holds JSON. */
    fun json(name: String): JsonElement = Json.parseToJsonElement(parameters.getValue(name))

    override fun toString(): String = "$parameters, problems: $problems"
}

/** How often an event was recorded, as the server counted it, and the sum of its values. */
data class EventTotal(val count: Int, val sum: Double)

/** The app [id] of [server], to which the SDK sends with [key]. */
class ServerApp(private val server: CountlyServer, private val id: String, val key: String) {
    private suspend fun read(path: String, vararg parameters: Pair<String, String>): JsonElement =
        server.read(path, "app_id" to id, *parameters)

    /** Every request of the app the server logged, in the order they arrived. */
    suspend fun requests(): List<LoggedRequest> =
        read("/o", "method" to "logs").jsonObject.getValue("logs").jsonArray
            .map { it.jsonObject }
            .sortedBy { it.getValue("reqts").jsonPrimitive.double }
            .map { log ->
                //in a text that is JSON the server escapes the texts inside it, so it is parsed as it came
                val parameters = Json.parseToJsonElement(log.getValue("q").jsonPrimitive.content).jsonObject
                    .mapValues { (_, value) -> (value as? JsonPrimitive)?.content ?: value.toString() }
                //the server writes false in place of an empty list
                LoggedRequest(parameters, (log["p"] as? JsonArray).orEmpty().map { it.jsonPrimitive.content })
            }

    /** Every event of the key [key] in the requests the server logged. */
    suspend fun loggedEvents(key: String): List<JsonObject> =
        requests().filter { "events" in it.parameters }
            .flatMap { it.json("events").jsonArray }
            .map { it.jsonObject }
            .filter { it.text("key") == key }

    /** What the server counted of the event [key], over all years. */
    suspend fun eventTotal(key: String): EventTotal {
        val years = read("/o", "method" to "events", "event" to key).jsonObject.filterKeys { it.toIntOrNull() != null }.values.map { it.jsonObject }
        return EventTotal(years.sumOf { it["c"]?.jsonPrimitive?.int ?: 0 }, years.sumOf { it["s"]?.jsonPrimitive?.double ?: 0.0 })
    }

    /** How often each view was seen, by its name. */
    suspend fun viewCounts(): Map<String, Int> =
        read("/o", "method" to "views", "action" to "getTable", "period" to "day", "iDisplayStart" to "0", "iDisplayLength" to "100")
            .jsonObject.getValue("aaData").jsonArray.map { it.jsonObject }
            .associate { it.text("view") to it.getValue("t").jsonPrimitive.int }

    /** The server's counts of the app's crashes: `total`, `fatal`, `nonfatal` and more. */
    suspend fun crashCounts(): JsonObject = read("/o", "method" to "crashes", "graph" to "1").jsonObject.getValue("crashes").jsonObject

    /** The app's users as the server keeps them: `did` is a user's device ID, and `sc` the count of their sessions. */
    suspend fun users(): List<JsonObject> =
        read("/o/export/db", "db" to "countly", "collection" to "app_users$id", "type" to "json").jsonArray.map { it.jsonObject }

    /** Gives the remote config parameter [key] the value [value]. */
    suspend fun addRemoteConfig(key: String, value: String) {
        read(
            "/i/remote-config/add-parameter",
            "parameter" to buildJsonObject {
                put("parameter_key", key)
                put("default_value", value)
                put("description", "")
                put("conditions", JsonArray(emptyList()))
                put("status", "Running")
            }.toString(),
        )
    }
}

/**
 * The text at [name], as the SDK sent it: the server escapes HTML in the texts its read API gives. It leaves a text as it
 * is when entities such as `&amp;` are all there would be to escape, and this reads those entities as characters.
 */
fun JsonObject.text(name: String): String =
    getValue(name).jsonPrimitive.content
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        //last, so that an entity the app itself wrote stays as it was
        .replace("&amp;", "&")
