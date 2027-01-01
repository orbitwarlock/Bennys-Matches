package com.apexsports.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.apexsports.app.core.CredentialRedactor
import com.apexsports.app.domain.model.DiagnosticEntry
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.IptvCategory
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReminderItem
import com.apexsports.app.domain.model.TeamInfo
import java.io.File

/**
 * High-performance indexed SQLite database (WAL mode) designed to handle
 * 60,000+ IPTV channels, large XMLTV guides, local sports search cache,
 * reminders, and redacted diagnostic logs with low memory consumption.
 */
class MatchdayDatabase(private val context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS channels (
                id TEXT PRIMARY KEY,
                playlist_id TEXT NOT NULL,
                playlist_name TEXT NOT NULL,
                name TEXT NOT NULL,
                name_lower TEXT NOT NULL,
                stream_url TEXT NOT NULL,
                fallback_url TEXT,
                logo_url TEXT,
                group_title TEXT NOT NULL,
                category_id TEXT,
                tvg_id TEXT,
                tvg_name TEXT,
                epg_channel_id TEXT,
                language TEXT NOT NULL,
                catchup_type TEXT,
                catchup_days INTEGER NOT NULL DEFAULT 0,
                catchup_source TEXT,
                is_ppv INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_playlist ON channels(playlist_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_group ON channels(group_title)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_name ON channels(name_lower)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_tvg ON channels(tvg_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_ppv ON channels(is_ppv)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_catchup ON channels(catchup_days)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS epg_programs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source_playlist_id TEXT NOT NULL,
                channel_tvg_id TEXT NOT NULL,
                title TEXT NOT NULL,
                title_lower TEXT NOT NULL,
                description TEXT,
                start_epoch INTEGER NOT NULL,
                end_epoch INTEGER NOT NULL,
                is_live_flag INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_epg_tvg_time ON epg_programs(channel_tvg_id, start_epoch, end_epoch)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_epg_source ON epg_programs(source_playlist_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_epg_time ON epg_programs(end_epoch)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS schedule_cache (
                composite_key TEXT PRIMARY KEY,
                event_id TEXT NOT NULL,
                league_id TEXT NOT NULL,
                league_subtitle TEXT,
                state TEXT NOT NULL,
                status_detail TEXT NOT NULL,
                short_detail TEXT NOT NULL,
                start_iso TEXT,
                start_epoch INTEGER,
                away_id TEXT,
                away_abbrev TEXT,
                away_name TEXT,
                away_short TEXT,
                away_logo TEXT,
                away_color TEXT,
                away_score TEXT,
                away_record TEXT,
                away_winner INTEGER,
                home_id TEXT,
                home_abbrev TEXT,
                home_name TEXT,
                home_short TEXT,
                home_logo TEXT,
                home_color TEXT,
                home_score TEXT,
                home_record TEXT,
                home_winner INTEGER,
                broadcasts_csv TEXT,
                venue TEXT,
                provider TEXT,
                is_ppv INTEGER,
                event_title TEXT,
                search_blob TEXT NOT NULL,
                cached_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sched_search ON schedule_cache(search_blob)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sched_time ON schedule_cache(start_epoch)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_sched_league ON schedule_cache(league_id, start_epoch)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS reminders (
                id TEXT PRIMARY KEY,
                event_id TEXT NOT NULL,
                league_id TEXT NOT NULL,
                title TEXT NOT NULL,
                start_epoch INTEGER NOT NULL,
                minutes_before INTEGER NOT NULL,
                is_team_auto INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS diagnostics (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                category TEXT NOT NULL,
                message TEXT NOT NULL,
                is_error INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS artwork_cache (
                cache_key TEXT PRIMARY KEY,
                image_url TEXT NOT NULL,
                fetched_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // --- Channels ---

    fun replacePlaylistChannels(
        playlistId: String,
        channels: List<IptvChannel>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null
    ) {
        val db = writableDatabase
        val total = channels.size
        db.beginTransaction()
        try {
            db.delete("channels", "playlist_id = ?", arrayOf(playlistId))
            insertChannelsIntoOpenTransaction(db, channels, onProgress)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Inserts a chunk of channels into a staging playlist ID so streaming Xtream/M3U imports
     * never hold 60,000 channels in RAM AND never wipe the live playlist if the network fails.
     */
    fun deleteChannelsForPlaylistId(playlistId: String) {
        writableDatabase.delete("channels", "playlist_id = ?", arrayOf(playlistId))
    }

    fun insertChannelsBatch(channels: List<IptvChannel>) {
        if (channels.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            insertChannelsIntoOpenTransaction(db, channels, onProgress = null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun swapStagedPlaylistChannels(stagingId: String, targetPlaylistId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("channels", "playlist_id = ?", arrayOf(targetPlaylistId))
            val prefix = "${stagingId}_"
            val targetPrefix = "${targetPlaylistId}_"
            // Rename staged row IDs & playlist_id atomically inside SQLite
            db.execSQL(
                "UPDATE channels SET id = ? || substr(id, ?), playlist_id = ? WHERE playlist_id = ?",
                arrayOf(targetPrefix, prefix.length + 1, targetPlaylistId, stagingId)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insertChannelsIntoOpenTransaction(
        db: SQLiteDatabase,
        channels: List<IptvChannel>,
        onProgress: ((done: Int, total: Int) -> Unit)?
    ) {
        val total = channels.size
        val stmt = db.compileStatement(
            """
            INSERT OR REPLACE INTO channels (
                id, playlist_id, playlist_name, name, name_lower, stream_url,
                fallback_url, logo_url, group_title, category_id, tvg_id, tvg_name,
                epg_channel_id, language, catchup_type, catchup_days, catchup_source, is_ppv
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        )
        for ((idx, ch) in channels.withIndex()) {
            stmt.clearBindings()
            stmt.bindString(1, ch.id)
            stmt.bindString(2, ch.playlistId)
            stmt.bindString(3, ch.playlistName)
            stmt.bindString(4, ch.name)
            stmt.bindString(5, ch.name.lowercase())
            stmt.bindString(6, ch.streamUrl)
            bindNullableString(stmt, 7, ch.fallbackStreamUrl)
            bindNullableString(stmt, 8, ch.logoUrl)
            stmt.bindString(9, ch.groupTitle)
            bindNullableString(stmt, 10, ch.categoryId)
            bindNullableString(stmt, 11, ch.tvgId)
            bindNullableString(stmt, 12, ch.tvgName)
            bindNullableString(stmt, 13, ch.epgChannelId)
            stmt.bindString(14, ch.language)
            bindNullableString(stmt, 15, ch.catchupType)
            stmt.bindLong(16, ch.catchupDays.toLong())
            bindNullableString(stmt, 17, ch.catchupSource)
            stmt.bindLong(18, if (ch.isPpv) 1L else 0L)
            stmt.executeInsert()
            val done = idx + 1
            if (onProgress != null && (done % 1_000 == 0 || done == total)) {
                onProgress(done, total)
            }
        }
    }

    fun deletePlaylistData(playlistId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("channels", "playlist_id = ?", arrayOf(playlistId))
            db.delete("epg_programs", "source_playlist_id = ?", arrayOf(playlistId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getChannelsForPlaylists(enabledPlaylistIds: List<String>): List<IptvChannel> {
        if (enabledPlaylistIds.isEmpty()) return emptyList()
        val placeholders = enabledPlaylistIds.joinToString(",") { "?" }
        val result = ArrayList<IptvChannel>(1024)
        readableDatabase.rawQuery(
            "SELECT * FROM channels WHERE playlist_id IN ($placeholders) ORDER BY rowid ASC",
            enabledPlaylistIds.toTypedArray()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToChannel(cursor))
            }
        }
        return result
    }

    fun queryChannelsPaged(
        enabledPlaylistIds: List<String>,
        playlistFilterId: String? = null,
        category: String? = null,
        ppvOnly: Boolean = false,
        searchQuery: String = "",
        limit: Int = 150,
        offset: Int = 0
    ): List<IptvChannel> {
        val ids = if (playlistFilterId != null && playlistFilterId in enabledPlaylistIds) {
            listOf(playlistFilterId)
        } else {
            enabledPlaylistIds
        }
        if (ids.isEmpty()) return emptyList()

        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        where.add("playlist_id IN (${ids.joinToString(",") { "?" }})")
        args.addAll(ids)

        if (!category.isNullOrBlank()) {
            where.add("group_title = ?")
            args.add(category)
        }
        if (ppvOnly) {
            where.add("is_ppv = 1")
        }
        if (searchQuery.isNotBlank()) {
            val q = "%${searchQuery.trim().lowercase()}%"
            where.add("(name_lower LIKE ? OR LOWER(group_title) LIKE ?)")
            args.add(q)
            args.add(q)
        }

        val sql = "SELECT * FROM channels WHERE ${where.joinToString(" AND ")} ORDER BY name_lower ASC LIMIT $limit OFFSET $offset"
        val result = ArrayList<IptvChannel>(limit.coerceAtMost(200))
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) result.add(cursorToChannel(c))
        }
        return result
    }

    fun getCatchupChannels(enabledPlaylistIds: List<String>): List<IptvChannel> {
        if (enabledPlaylistIds.isEmpty()) return emptyList()
        val placeholders = enabledPlaylistIds.joinToString(",") { "?" }
        val result = ArrayList<IptvChannel>()
        readableDatabase.rawQuery(
            "SELECT * FROM channels WHERE playlist_id IN ($placeholders) AND (catchup_days > 0 OR catchup_type IS NOT NULL)",
            enabledPlaylistIds.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) result.add(cursorToChannel(c))
        }
        return result
    }

    fun getCategoriesForPlaylists(enabledPlaylistIds: List<String>): List<IptvCategory> {
        if (enabledPlaylistIds.isEmpty()) return emptyList()
        val placeholders = enabledPlaylistIds.joinToString(",") { "?" }
        val result = mutableListOf<IptvCategory>()
        readableDatabase.rawQuery(
            """
            SELECT group_title, COUNT(*) AS cnt, MAX(is_ppv) AS has_ppv
            FROM channels
            WHERE playlist_id IN ($placeholders)
            GROUP BY group_title
            ORDER BY group_title COLLATE NOCASE ASC
            """.trimIndent(),
            enabledPlaylistIds.toTypedArray()
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0)
                result.add(
                    IptvCategory(
                        id = name,
                        name = name,
                        channelCount = c.getInt(1),
                        isPpv = c.getInt(2) == 1
                    )
                )
            }
        }
        return result
    }

    fun countChannelsForPlaylist(playlistId: String): Int {
        readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM channels WHERE playlist_id = ?",
            arrayOf(playlistId)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    // --- EPG Programs ---

    fun clearPlaylistEpgAndPrune(sourcePlaylistId: String, keepSinceMillis: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("epg_programs", "source_playlist_id = ?", arrayOf(sourcePlaylistId))
            db.delete("epg_programs", "end_epoch < ?", arrayOf(keepSinceMillis.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun insertEpgBatch(sourcePlaylistId: String, programs: List<EpgProgram>, keepSinceMillis: Long) {
        if (programs.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                """
                INSERT INTO epg_programs (
                    source_playlist_id, channel_tvg_id, title, title_lower,
                    description, start_epoch, end_epoch, is_live_flag
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            for (p in programs) {
                if (p.endEpochMillis < keepSinceMillis) continue
                stmt.clearBindings()
                stmt.bindString(1, sourcePlaylistId)
                stmt.bindString(2, p.channelTvgId.lowercase())
                stmt.bindString(3, p.title)
                stmt.bindString(4, p.title.lowercase())
                bindNullableString(stmt, 5, p.description)
                stmt.bindLong(6, p.startEpochMillis)
                stmt.bindLong(7, p.endEpochMillis)
                stmt.bindLong(8, if (p.isLiveFlag) 1L else 0L)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceEpgPrograms(sourcePlaylistId: String, programs: List<EpgProgram>, keepSinceMillis: Long) {
        clearPlaylistEpgAndPrune(sourcePlaylistId, keepSinceMillis)
        insertEpgBatch(sourcePlaylistId, programs, keepSinceMillis)
    }

    fun getCurrentProgramsByTvgId(nowMillis: Long = System.currentTimeMillis()): Map<String, EpgProgram> {
        val map = HashMap<String, EpgProgram>()
        readableDatabase.rawQuery(
            """
            SELECT id, source_playlist_id, channel_tvg_id, title, description, start_epoch, end_epoch, is_live_flag
            FROM epg_programs
            WHERE start_epoch <= ? AND end_epoch >= ?
            """.trimIndent(),
            arrayOf(nowMillis.toString(), nowMillis.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val p = EpgProgram(
                    id = c.getLong(0),
                    sourcePlaylistId = c.getString(1),
                    channelTvgId = c.getString(2),
                    title = c.getString(3),
                    description = c.getString(4),
                    startEpochMillis = c.getLong(5),
                    endEpochMillis = c.getLong(6),
                    isLiveFlag = c.getInt(7) == 1
                )
                map[p.channelTvgId] = p
            }
        }
        return map
    }

    fun getProgramsInWindow(startMillis: Long, endMillis: Long): List<EpgProgram> {
        val list = ArrayList<EpgProgram>()
        readableDatabase.rawQuery(
            """
            SELECT id, source_playlist_id, channel_tvg_id, title, description, start_epoch, end_epoch, is_live_flag
            FROM epg_programs
            WHERE end_epoch >= ? AND start_epoch <= ?
            ORDER BY start_epoch DESC
            """.trimIndent(),
            arrayOf(startMillis.toString(), endMillis.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    EpgProgram(
                        id = c.getLong(0),
                        sourcePlaylistId = c.getString(1),
                        channelTvgId = c.getString(2),
                        title = c.getString(3),
                        description = c.getString(4),
                        startEpochMillis = c.getLong(5),
                        endEpochMillis = c.getLong(6),
                        isLiveFlag = c.getInt(7) == 1
                    )
                )
            }
        }
        return list
    }

    /**
     * Indexed replay EPG lookup: queries strictly by channel_tvg_id (chunked to stay well under
     * SQLite's bind-parameter limit) so SQLite hits idx_epg_tvg_time instead of scanning every
     * non-catchup channel across the full 54-hour window.
     */
    fun getProgramsForTvgIds(
        tvgIdsLower: Set<String>,
        startMillis: Long,
        endMillis: Long
    ): List<EpgProgram> {
        if (tvgIdsLower.isEmpty()) return emptyList()
        val normalizedIds = tvgIdsLower.asSequence()
            .map { it.lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
        if (normalizedIds.isEmpty()) return emptyList()

        val list = ArrayList<EpgProgram>()
        val startArg = startMillis.toString()
        val endArg = endMillis.toString()
        val db = readableDatabase

        for (chunk in normalizedIds.chunked(400)) {
            val placeholders = chunk.joinToString(",") { "?" }
            val args = Array(chunk.size + 2) { idx ->
                when (idx) {
                    chunk.size -> startArg
                    chunk.size + 1 -> endArg
                    else -> chunk[idx]
                }
            }
            db.rawQuery(
                """
                SELECT id, source_playlist_id, channel_tvg_id, title, description, start_epoch, end_epoch, is_live_flag
                FROM epg_programs
                WHERE channel_tvg_id IN ($placeholders)
                  AND end_epoch >= ?
                  AND start_epoch <= ?
                  AND LENGTH(title) >= 5
                """.trimIndent(),
                args
            ).use { c ->
                while (c.moveToNext()) {
                    val tvg = c.getString(2)?.lowercase() ?: continue
                    val title = c.getString(3) ?: continue
                    list.add(
                        EpgProgram(
                            id = c.getLong(0),
                            sourcePlaylistId = c.getString(1),
                            channelTvgId = tvg,
                            title = title,
                            description = c.getString(4),
                            startEpochMillis = c.getLong(5),
                            endEpochMillis = c.getLong(6),
                            isLiveFlag = c.getInt(7) == 1
                        )
                    )
                }
            }
        }
        list.sortByDescending { it.startEpochMillis }
        return list
    }

    fun getEpgProgramCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM epg_programs", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getEpgCoveragePercent(enabledPlaylistIds: List<String>): Int {
        if (enabledPlaylistIds.isEmpty()) return 0
        val placeholders = enabledPlaylistIds.joinToString(",") { "?" }
        val total = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM channels WHERE playlist_id IN ($placeholders)",
            enabledPlaylistIds.toTypedArray()
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        if (total == 0) return 0

        val covered = readableDatabase.rawQuery(
            """
            SELECT COUNT(DISTINCT c.id)
            FROM channels c
            INNER JOIN epg_programs e ON LOWER(c.tvg_id) = e.channel_tvg_id
            WHERE c.playlist_id IN ($placeholders)
            """.trimIndent(),
            enabledPlaylistIds.toTypedArray()
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

        return ((covered * 100) / total).coerceIn(0, 100)
    }

    fun clearEpgCache() {
        writableDatabase.delete("epg_programs", null, null)
    }

    // --- Sports Schedule Cache (Global Search) ---

    fun upsertScheduleGames(games: List<Game>) {
        if (games.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                """
                INSERT OR REPLACE INTO schedule_cache (
                    composite_key, event_id, league_id, league_subtitle, state, status_detail, short_detail,
                    start_iso, start_epoch,
                    away_id, away_abbrev, away_name, away_short, away_logo, away_color, away_score, away_record, away_winner,
                    home_id, home_abbrev, home_name, home_short, home_logo, home_color, home_score, home_record, home_winner,
                    broadcasts_csv, venue, provider, is_ppv, event_title, search_blob, cached_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            for (g in games) {
                val searchBlob = buildString {
                    append(g.league.label).append(' ').append(g.league.fullName).append(' ')
                    append(g.awayTeam.abbreviation).append(' ').append(g.awayTeam.displayName).append(' ')
                    append(g.homeTeam.abbreviation).append(' ').append(g.homeTeam.displayName).append(' ')
                    g.eventTitle?.let { append(it).append(' ') }
                    g.bouts.forEach { append(it.redCorner).append(' ').append(it.blueCorner).append(' ') }
                }.lowercase()

                stmt.clearBindings()
                stmt.bindString(1, g.compositeKey)
                stmt.bindString(2, g.id)
                stmt.bindString(3, g.league.id)
                bindNullableString(stmt, 4, g.leagueSubtitle)
                stmt.bindString(5, g.state.name)
                stmt.bindString(6, g.statusDetail)
                stmt.bindString(7, g.shortDetail)
                bindNullableString(stmt, 8, g.startTimeIso)
                if (g.startEpochMillis != null) stmt.bindLong(9, g.startEpochMillis) else stmt.bindNull(9)

                stmt.bindString(10, g.awayTeam.id)
                stmt.bindString(11, g.awayTeam.abbreviation)
                stmt.bindString(12, g.awayTeam.displayName)
                stmt.bindString(13, g.awayTeam.shortDisplayName)
                bindNullableString(stmt, 14, g.awayTeam.logoUrl)
                bindNullableString(stmt, 15, g.awayTeam.colorHex)
                stmt.bindString(16, g.awayTeam.score)
                bindNullableString(stmt, 17, g.awayTeam.record)
                stmt.bindLong(18, if (g.awayTeam.isWinner) 1L else 0L)

                stmt.bindString(19, g.homeTeam.id)
                stmt.bindString(20, g.homeTeam.abbreviation)
                stmt.bindString(21, g.homeTeam.displayName)
                stmt.bindString(22, g.homeTeam.shortDisplayName)
                bindNullableString(stmt, 23, g.homeTeam.logoUrl)
                bindNullableString(stmt, 24, g.homeTeam.colorHex)
                stmt.bindString(25, g.homeTeam.score)
                bindNullableString(stmt, 26, g.homeTeam.record)
                stmt.bindLong(27, if (g.homeTeam.isWinner) 1L else 0L)

                bindNullableString(stmt, 28, g.broadcasts.joinToString("|"))
                bindNullableString(stmt, 29, g.venue)
                stmt.bindString(30, g.sourceProvider)
                stmt.bindLong(31, if (g.isPpv) 1L else 0L)
                bindNullableString(stmt, 32, g.eventTitle)
                stmt.bindString(33, searchBlob)
                stmt.bindLong(34, now)
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun searchCachedGames(query: String, limit: Int = 80): List<Game> {
        val trimmed = query.trim().lowercase()
        val sql = if (trimmed.isEmpty()) {
            "SELECT * FROM schedule_cache ORDER BY start_epoch DESC LIMIT $limit"
        } else {
            "SELECT * FROM schedule_cache WHERE search_blob LIKE ? ORDER BY start_epoch DESC LIMIT $limit"
        }
        val args = if (trimmed.isEmpty()) null else arrayOf("%$trimmed%")
        val results = mutableListOf<Game>()
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                cursorToGame(c)?.let(results::add)
            }
        }
        return results
    }

    fun getCachedGamesForLeague(leagueId: String, limit: Int = 80): List<Game> {
        val results = mutableListOf<Game>()
        readableDatabase.rawQuery(
            "SELECT * FROM schedule_cache WHERE league_id = ? ORDER BY start_epoch DESC LIMIT $limit",
            arrayOf(leagueId)
        ).use { c ->
            while (c.moveToNext()) {
                cursorToGame(c)?.let(results::add)
            }
        }
        return results
    }

    private fun cursorToGame(c: android.database.Cursor): Game? {
        val league = League.fromId(c.getString(2)) ?: return null
        return Game(
            id = c.getString(1),
            league = league,
            leagueSubtitle = c.getString(3),
            state = runCatching { GameState.valueOf(c.getString(4)) }.getOrDefault(GameState.PRE),
            statusDetail = c.getString(5),
            shortDetail = c.getString(6),
            startTimeIso = c.getString(7),
            startEpochMillis = if (c.isNull(8)) null else c.getLong(8),
            awayTeam = TeamInfo(
                id = c.getString(9).orEmpty(),
                abbreviation = c.getString(10).orEmpty(),
                displayName = c.getString(11).orEmpty(),
                shortDisplayName = c.getString(12).orEmpty(),
                logoUrl = c.getString(13),
                colorHex = c.getString(14),
                alternateColorHex = null,
                score = c.getString(15).orEmpty(),
                record = c.getString(16),
                isHome = false,
                isWinner = c.getInt(17) == 1
            ),
            homeTeam = TeamInfo(
                id = c.getString(18).orEmpty(),
                abbreviation = c.getString(19).orEmpty(),
                displayName = c.getString(20).orEmpty(),
                shortDisplayName = c.getString(21).orEmpty(),
                logoUrl = c.getString(22),
                colorHex = c.getString(23),
                alternateColorHex = null,
                score = c.getString(24).orEmpty(),
                record = c.getString(25),
                isHome = true,
                isWinner = c.getInt(26) == 1
            ),
            broadcasts = c.getString(27).orEmpty().split("|").filter { it.isNotBlank() },
            venue = c.getString(28),
            sourceProvider = c.getString(29) ?: "ESPN",
            isPpv = c.getInt(30) == 1,
            eventTitle = c.getString(31)
        )
    }

    fun clearScheduleCache() {
        writableDatabase.delete("schedule_cache", null, null)
    }

    // --- Reminders ---

    fun upsertReminder(item: ReminderItem) {
        val cv = ContentValues().apply {
            put("id", item.id)
            put("event_id", item.eventId)
            put("league_id", item.leagueId)
            put("title", item.title)
            put("start_epoch", item.startEpochMillis)
            put("minutes_before", item.minutesBefore)
            put("is_team_auto", if (item.isTeamAuto) 1 else 0)
        }
        writableDatabase.insertWithOnConflict("reminders", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteReminder(id: String) {
        writableDatabase.delete("reminders", "id = ?", arrayOf(id))
    }

    fun getAllReminders(): List<ReminderItem> {
        val list = mutableListOf<ReminderItem>()
        readableDatabase.rawQuery("SELECT * FROM reminders ORDER BY start_epoch ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ReminderItem(
                        id = c.getString(0),
                        eventId = c.getString(1),
                        leagueId = c.getString(2),
                        title = c.getString(3),
                        startEpochMillis = c.getLong(4),
                        minutesBefore = c.getInt(5),
                        isTeamAuto = c.getInt(6) == 1
                    )
                )
            }
        }
        return list
    }

    // --- Diagnostics (strictly redacted) ---

    fun logDiagnostic(category: String, message: String, isError: Boolean = false) {
        runCatching {
            val redacted = CredentialRedactor.redact(message)
            val cv = ContentValues().apply {
                put("timestamp_ms", System.currentTimeMillis())
                put("category", category.take(40))
                put("message", redacted)
                put("is_error", if (isError) 1 else 0)
            }
            val db = writableDatabase
            db.insert("diagnostics", null, cv)
            // Keep rolling cap of 200 entries
            db.execSQL(
                "DELETE FROM diagnostics WHERE id NOT IN (SELECT id FROM diagnostics ORDER BY id DESC LIMIT 200)"
            )
        }
    }

    fun getDiagnostics(limit: Int = 100): List<DiagnosticEntry> {
        val list = mutableListOf<DiagnosticEntry>()
        readableDatabase.rawQuery(
            "SELECT id, timestamp_ms, category, message, is_error FROM diagnostics ORDER BY id DESC LIMIT $limit",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    DiagnosticEntry(
                        id = c.getLong(0),
                        timestampMillis = c.getLong(1),
                        category = c.getString(2),
                        message = c.getString(3),
                        isError = c.getInt(4) == 1
                    )
                )
            }
        }
        return list
    }

    fun clearDiagnostics() {
        writableDatabase.delete("diagnostics", null, null)
    }

    fun getDatabaseSizeBytes(): Long {
        val dbFile = context.getDatabasePath(DB_NAME)
        val walFile = File(dbFile.path + "-wal")
        val shmFile = File(dbFile.path + "-shm")
        return listOf(dbFile, walFile, shmFile).sumOf { if (it.exists()) it.length() else 0L }
    }

    private fun cursorToChannel(c: android.database.Cursor): IptvChannel = IptvChannel(
        id = c.getString(0),
        playlistId = c.getString(1),
        playlistName = c.getString(2),
        name = c.getString(3),
        streamUrl = c.getString(5),
        fallbackStreamUrl = c.getString(6),
        logoUrl = c.getString(7),
        groupTitle = c.getString(8),
        categoryId = c.getString(9),
        tvgId = c.getString(10),
        tvgName = c.getString(11),
        epgChannelId = c.getString(12),
        language = c.getString(13) ?: "unknown",
        catchupType = c.getString(14),
        catchupDays = c.getInt(15),
        catchupSource = c.getString(16),
        isPpv = c.getInt(17) == 1
    )

    private fun bindNullableString(stmt: android.database.sqlite.SQLiteStatement, index: Int, value: String?) {
        if (value == null) stmt.bindNull(index) else stmt.bindString(index, value)
    }

    // --- Artwork Cache (stadium / matchup backdrops) ---

    fun getCachedArtworkUrl(key: String, maxAgeMillis: Long): String? {
        readableDatabase.rawQuery(
            "SELECT image_url, fetched_at FROM artwork_cache WHERE cache_key = ? LIMIT 1",
            arrayOf(key)
        ).use { c ->
            if (!c.moveToFirst()) return null
            val url = c.getString(0) ?: ""
            val fetchedAt = c.getLong(1)
            val effectiveTtl = if (url.isEmpty()) minOf(maxAgeMillis, 6 * 3600_000L) else maxAgeMillis
            return if (System.currentTimeMillis() - fetchedAt < effectiveTtl) url else null
        }
    }

    fun upsertArtworkUrl(key: String, imageUrl: String) {
        val values = ContentValues().apply {
            put("cache_key", key)
            put("image_url", imageUrl)
            put("fetched_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("artwork_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    companion object {
        private const val DB_NAME = "matchday.db"
        private const val DB_VERSION = 3
    }
}
