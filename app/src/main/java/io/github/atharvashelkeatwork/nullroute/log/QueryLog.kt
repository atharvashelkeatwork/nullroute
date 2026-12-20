package io.github.atharvashelkeatwork.nullroute.log

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How a DNS query ended. */
enum class QueryLogOutcome { BLOCKED, ALLOWED, FAILED }

/** One line in the live DNS feed. [detail] is the matched rule or upstream source. */
data class QueryLogEntry(
    val id: Long,
    val domain: String,
    val outcome: QueryLogOutcome,
    val detail: String? = null,
    val timestampMillis: Long = 0,
)

/**
 * Bounded, thread-safe ring buffer of recent DNS queries.
 *
 * The VPN service writes from its packet handlers while the UI reads the
 * exposed [StateFlow]; newest entries come first. The log is deliberately
 * capped so a DNS flood can never grow memory without bound.
 */
class QueryLogStore(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val lock = Any()
    private var nextId = 1L
    private val _entries = MutableStateFlow<List<QueryLogEntry>>(emptyList())

    val entries: StateFlow<List<QueryLogEntry>> = _entries.asStateFlow()

    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    fun record(domain: String, outcome: QueryLogOutcome, detail: String? = null) {
        synchronized(lock) {
            val entry = QueryLogEntry(
                id = nextId++,
                domain = domain.lowercase(Locale.ROOT),
                outcome = outcome,
                detail = detail,
                timestampMillis = clock(),
            )
            _entries.value = (listOf(entry) + _entries.value).take(maxEntries)
        }
    }

    fun clear() {
        synchronized(lock) { _entries.value = emptyList() }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 500

        /**
         * Search/filter used by the Logs tab. A blank [query] matches every
         * domain and a null [outcome] means "all outcomes".
         */
        fun filter(
            entries: List<QueryLogEntry>,
            query: String,
            outcome: QueryLogOutcome? = null,
        ): List<QueryLogEntry> {
            val needle = query.trim().lowercase(Locale.ROOT)
            return entries.filter { entry ->
                (outcome == null || entry.outcome == outcome) &&
                    (needle.isEmpty() || entry.domain.contains(needle))
            }
        }
    }
}

/** Process-wide log, shared by the VPN service (writer) and the UI (reader). */
object QueryLogRepository {
    val store: QueryLogStore = QueryLogStore()
}
