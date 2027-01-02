package com.apexsports.app.core

import android.util.Base64
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.StreamFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Lightweight local-network HTTP server for Benny's Matches Android TV (port 8765).
 *
 * Serves:
 * 1. GET /setup (QR wizard — NO mobile app needed!): enter Xtream/M3U, then pick leagues & favorite teams.
 * 2. GET /watch (Web Remote — screenshot #10): pick a live game on your phone to play directly on TV.
 * 3. POST /api/pair/transfer (fixed encrypted transfer endpoint for mobile "Send to Android TV").
 *
 * Uses pure java.net.ServerSocket (zero extra deps, minimal RAM on Onn 4K TV boxes).
 */
class TvWebServer(
    private val container: AppContainer,
    private val onPlayChannelOnTv: (String) -> Unit = {},
    private val onPlaySpecificChannelOnTv: (channelId: String, compositeKey: String, matchupLabel: String) -> Unit = { _, key, _ -> onPlayChannelOnTv(key) },
    private val onGetLiveGames: () -> List<com.apexsports.app.domain.model.Game> = { emptyList() },
    private val onConfigChanged: (String) -> Unit = {},
    private val port: Int = TvReceiveServer.DEFAULT_PORT
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var running = false
    @Volatile private var cachedLanIp: String = "127.0.0.1"
    @Volatile private var lastIpRefreshMs: Long = 0L
    @Volatile private var ipRefreshInFlight: Boolean = false
    @Volatile var pairingCode: String = generateCode()
        private set

    fun rotatePairingCode() {
        pairingCode = generateCode()
        refreshLanIp()
    }

    /** Refreshes the cached LAN IPv4 address asynchronously on Dispatchers.IO. */
    fun refreshLanIp() {
        if (ipRefreshInFlight) return
        ipRefreshInFlight = true
        scope.launch {
            try {
                cachedLanIp = getLocalIpAddress()
                lastIpRefreshMs = System.currentTimeMillis()
            } finally {
                ipRefreshInFlight = false
            }
        }
    }

    val baseUrl: String
        get() {
            val now = System.currentTimeMillis()
            if (cachedLanIp == "127.0.0.1" || now - lastIpRefreshMs > 15_000L) {
                refreshLanIp()
            }
            return "http://$cachedLanIp:$port"
        }

    val setupUrl: String get() = "$baseUrl/setup"
    val watchUrl: String get() = "$baseUrl/watch"

    fun start() {
        if (running) return
        running = true
        refreshLanIp()
        scope.launch {
            runCatching {
                val server = ServerSocket(port)
                serverSocket = server
                while (running) {
                    val client = server.accept()
                    scope.launch {
                        client.use { s -> runCatching { handleSocket(s) } }
                    }
                }
            }
            running = false
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private suspend fun handleSocket(socket: Socket) {
        if (System.currentTimeMillis() - lastIpRefreshMs > 15_000L) {
            refreshLanIp()
        }
        socket.soTimeout = 30_000
        val input = BufferedInputStream(socket.getInputStream())
        val requestLine = readAsciiLine(input) ?: return
        val parts = requestLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0].uppercase()
        val fullTarget = parts[1]
        val path = fullTarget.substringBefore("?")
        val query = fullTarget.substringAfter("?", "")

        var contentLength = 0
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
        }
        val body = if (contentLength in 1..2_048_000) {
            val buf = ByteArray(contentLength)
            var total = 0
            while (total < contentLength) {
                val r = input.read(buf, total, contentLength - total)
                if (r < 0) break
                total += r
            }
            String(buf, 0, total, Charsets.UTF_8)
        } else ""

        when {
            method == "GET" && (path == "/" || path.startsWith("/setup")) -> {
                writeHtml(socket, buildSetupWizardHtml())
            }
            method == "GET" && path.startsWith("/watch") -> {
                writeHtml(socket, buildWebRemoteHtml())
            }
            method == "GET" && path == "/api/setup/progress" -> {
                val p = container.iptvRepository.importProgress.value
                val json = buildJsonObject {
                    put("active", p.isActive)
                    put("label", p.label)
                    put("detail", p.detail)
                    if (p.percent != null) put("percent", p.percent)
                }
                writeJson(socket, 200, json.toString())
            }
            method == "GET" && path == "/api/setup/state" -> {
                val hidden = container.settingsRepository.hiddenLeagues.first().map { it.id }.toSet()
                val favs = container.settingsRepository.favoriteTeams.first()
                val playlists = container.iptvRepository.playlists.first()
                val json = buildJsonObject {
                    put("playlists", buildJsonArray {
                        playlists.forEach { pl ->
                            add(buildJsonObject {
                                put("id", pl.id)
                                put("name", pl.name)
                                put("channels", pl.channelCount)
                                put("enabled", pl.isEnabled)
                            })
                        }
                    })
                    put("leagues", buildJsonArray {
                        League.concreteLeagues.forEach { lg ->
                            add(buildJsonObject {
                                put("id", lg.id)
                                put("label", lg.label)
                                put("fullName", lg.fullName)
                                put("enabled", lg.id !in hidden)
                            })
                        }
                    })
                    put("favorites", buildJsonArray {
                        favs.forEach { f ->
                            add(buildJsonObject {
                                put("key", f.key)
                                put("leagueId", f.leagueId)
                                put("id", f.teamId)
                                put("abbrev", f.abbreviation)
                                put("name", f.displayName)
                                put("logo", f.logoUrl.orEmpty())
                                put("color", f.colorHex.orEmpty())
                            })
                        }
                    })
                }
                writeJson(socket, 200, json.toString())
            }
            method == "GET" && path == "/api/setup/teams" -> {
                val leagueId = parseQueryParam(query, "league") ?: "nfl"
                val lg = League.fromId(leagueId) ?: League.NFL
                val teams = container.espnRepository.fetchTeamsForLeague(lg)
                val arr = buildJsonArray {
                    teams.forEach { t ->
                        add(buildJsonObject {
                            put("id", t.id)
                            put("key", t.favoriteKey(lg))
                            put("name", t.displayName)
                            put("abbrev", t.abbreviation)
                            put("logo", t.logoUrl.orEmpty())
                            put("color", t.colorHex.orEmpty())
                        })
                    }
                }
                writeJson(socket, 200, arr.toString())
            }
            method == "POST" && path == "/api/setup/playlist/delete" -> {
                val obj = runCatching { NetworkModule.json.parseToJsonElement(body).jsonObject }.getOrNull()
                val id = obj?.get("id")?.jsonPrimitive?.content.orEmpty()
                if (id.isNotBlank()) {
                    val name = container.iptvRepository.playlists.value.firstOrNull { it.id == id }?.name ?: "Playlist"
                    container.iptvRepository.removePlaylist(id)
                    onConfigChanged("Deleted playlist \"$name\" from phone setup")
                    writeJson(socket, 200, buildJsonObject { put("ok", true); put("name", name) }.toString())
                } else {
                    writeJson(socket, 400, buildJsonObject { put("ok", false); put("error", "Missing playlist ID") }.toString())
                }
            }
            method == "POST" && path == "/api/setup/playlist" -> {
                val res = handleAddPlaylist(body)
                writeJson(socket, if (res.first) 200 else 400, res.second)
            }
            method == "POST" && path == "/api/setup/prefs" -> {
                val res = handleSavePrefs(body)
                writeJson(socket, if (res.first) 200 else 400, res.second)
            }
            method == "GET" && path == "/api/watch/games" -> {
                val favKeys = container.settingsRepository.favoriteTeams.first().map { it.key }.toSet()
                val liveMem = runCatching { onGetLiveGames() }.getOrDefault(emptyList())
                val cachedDb = container.espnRepository.loadInstantCachedGames()
                val merged = LinkedHashMap<String, com.apexsports.app.domain.model.Game>()
                liveMem.forEach { merged[it.compositeKey] = it }
                cachedDb.forEach { if (!merged.containsKey(it.compositeKey)) merged[it.compositeKey] = it }
                val games = merged.values
                    .sortedWith(
                        compareBy<com.apexsports.app.domain.model.Game>(
                            { if (it.isLive) 0 else if (it.isUpcoming) 1 else 2 },
                            { if (it.hasFavoriteTeam(favKeys)) 0 else 1 },
                            { it.league.ordinal },
                            { it.startEpochMillis ?: Long.MAX_VALUE }
                        )
                    )
                    .take(60)
                val arr = buildJsonArray {
                    games.forEach { g ->
                        add(buildJsonObject {
                            put("id", g.id)
                            put("leagueId", g.league.id)
                            put("league", g.leagueSubtitle ?: g.league.label)
                            put("leagueLogo", g.league.cdnLogoUrl.orEmpty())
                            put("awayName", g.awayTeam.shortDisplayName.ifBlank { g.awayTeam.displayName })
                            put("awayLogo", g.awayTeam.logoUrl.orEmpty())
                            put("awayScore", g.awayTeam.score)
                            put("homeName", g.homeTeam.shortDisplayName.ifBlank { g.homeTeam.displayName })
                            put("homeLogo", g.homeTeam.logoUrl.orEmpty())
                            put("homeScore", g.homeTeam.score)
                            put("clock", if (g.isUpcoming) g.formattedLocalStartTime() else g.shortDetail.ifBlank { if (g.isFinal) "Final" else "Live" })
                            put("live", g.isLive)
                            put("final", g.isFinal)
                            put("upcoming", g.isUpcoming)
                            put("favorite", g.hasFavoriteTeam(favKeys))
                            put("matchup", g.displayMatchup)
                            put("compositeKey", g.compositeKey)
                        })
                    }
                }
                writeJson(socket, 200, arr.toString())
            }
            method == "GET" && path == "/api/watch/channels" -> {
                val key = parseQueryParam(query, "compositeKey").orEmpty()
                val liveMem = runCatching { onGetLiveGames() }.getOrDefault(emptyList())
                val cachedDb = container.espnRepository.loadInstantCachedGames()
                val game = (liveMem + cachedDb).firstOrNull { it.compositeKey == key }
                if (game == null) {
                    writeJson(socket, 404, buildJsonObject { put("ok", false); put("error", "Game not found") }.toString())
                } else {
                    val matches = withContext(Dispatchers.Default) {
                        val sharedIdx = container.channelIndexFlow.value
                        val idx = if (!sharedIdx.isEmpty) sharedIdx
                        else BroadcastMatcher.buildIndex(container.iptvRepository.channels.value)
                        BroadcastMatcher.matchGameIndexed(game, idx).take(25)
                    }
                    val arr = buildJsonArray {
                        matches.forEach { m ->
                            add(buildJsonObject {
                                put("id", m.channel.id)
                                put("name", m.channel.name)
                                put("playlist", m.channel.playlistName)
                                put("quality", m.qualityTag.orEmpty())
                                put("reason", m.matchReason ?: m.matchedBroadcast)
                                put("score", m.score)
                            })
                        }
                    }
                    writeJson(socket, 200, buildJsonObject {
                        put("ok", true)
                        put("matchup", game.displayMatchup)
                        put("channels", arr)
                    }.toString())
                }
            }
            method == "POST" && path == "/api/watch" -> {
                val obj = runCatching { NetworkModule.json.parseToJsonElement(body).jsonObject }.getOrNull()
                val key = obj?.get("compositeKey")?.jsonPrimitive?.content.orEmpty()
                val channelId = obj?.get("channelId")?.jsonPrimitive?.content.orEmpty()
                val matchup = obj?.get("matchup")?.jsonPrimitive?.content.orEmpty()
                if (key.isNotBlank() || channelId.isNotBlank()) {
                    if (channelId.isNotBlank()) {
                        onPlaySpecificChannelOnTv(channelId, key, matchup)
                    } else {
                        onPlayChannelOnTv(key)
                    }
                    writeJson(socket, 200, buildJsonObject { put("ok", true) }.toString())
                } else {
                    writeJson(socket, 400, buildJsonObject { put("ok", false); put("error", "Missing game or channel") }.toString())
                }
            }
            method == "POST" && path == "/api/pair/transfer" -> {
                val res = handleEncryptedMobileTransfer(body)
                if (res.first) {
                    writeJson(socket, 200, res.second)
                } else {
                    writeJson(socket, 403, res.second)
                }
            }
            else -> writeJson(socket, 404, """{"error":"not found"}""")
        }
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(128)
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b < 0) return if (sawAny) out.toString("UTF-8") else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString("UTF-8")
    }

    private suspend fun handleAddPlaylist(body: String): Pair<Boolean, String> = runCatching {
        val obj = NetworkModule.json.parseToJsonElement(body).jsonObject
        val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
        val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "My IPTV" }
        val format = container.settingsRepository.preferredStreamFormat.first()
        // Return immediately after importing channels (2-5s) instead of blocking the HTTP response on a 30-60s EPG download!
        val result = if (type.equals("m3u", ignoreCase = true)) {
            val url = obj["url"]?.jsonPrimitive?.content?.trim().orEmpty()
            val epg = obj["epgUrl"]?.jsonPrimitive?.content?.trim().orEmpty()
            require(url.isNotBlank()) { "Please enter an M3U URL." }
            container.iptvRepository.addOrUpdateM3uFromUrl(
                playlistName = name,
                playlistUrlInput = url,
                epgUrlInput = epg,
                refreshEpgAfterImport = false
            )
        } else {
            val server = obj["server"]?.jsonPrimitive?.content?.trim().orEmpty()
            val user = obj["username"]?.jsonPrimitive?.content?.trim().orEmpty()
            val pass = obj["password"]?.jsonPrimitive?.content?.trim().orEmpty()
            require(server.isNotBlank() && user.isNotBlank() && pass.isNotBlank()) { "All Xtream fields are required." }
            container.iptvRepository.addOrUpdateXtreamPlaylist(
                playlistName = name,
                serverInput = server,
                username = user,
                password = pass,
                preferredFormat = format,
                refreshEpgAfterImport = false
            )
        }
        val profile = result.getOrThrow()
        val epgScheduled = profile.epgUrl.isNotBlank()
        if (epgScheduled) {
            scope.launch {
                runCatching { container.iptvRepository.refreshGuideForPlaylist(profile.id, profile.epgUrl) }
            }
        }
        onConfigChanged("Added playlist \"${profile.name}\" (${profile.channelCount} channels)" + if (epgScheduled) " • Updating EPG…" else "")
        true to buildJsonObject {
            put("ok", true)
            put("id", profile.id)
            put("name", profile.name)
            put("channels", profile.channelCount)
            put("epgScheduled", epgScheduled)
        }.toString()
    }.getOrElse { err ->
        false to buildJsonObject {
            put("ok", false)
            put("error", err.localizedMessage ?: "Failed to add playlist")
        }.toString()
    }

    private suspend fun handleSavePrefs(body: String): Pair<Boolean, String> = runCatching {
        val obj = NetworkModule.json.parseToJsonElement(body).jsonObject
        val enabledIds = obj["enabledLeagueIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content }?.toSet()
        if (enabledIds != null && enabledIds.isNotEmpty()) {
            val hidden = League.concreteLeagues.filter { it.id !in enabledIds }.toSet()
            container.settingsRepository.setHiddenLeagues(hidden)
        }
        val favArr = obj["favoriteTeams"] as? JsonArray
        var favCount = 0
        if (favArr != null) {
            val favs = favArr.mapNotNull { el ->
                val o = el.jsonObject
                val lgId = o["leagueId"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val tid = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = o["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val abbrev = o["abbrev"]?.jsonPrimitive?.content ?: name.take(3).uppercase()
                FavoriteTeam(
                    key = "$lgId:$tid",
                    leagueId = lgId,
                    teamId = tid,
                    abbreviation = abbrev,
                    displayName = name,
                    logoUrl = o["logo"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                    colorHex = o["color"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                )
            }
            favCount = favs.size
            container.settingsRepository.replaceFavoriteTeams(favs)
        }
        val lgCount = enabledIds?.size ?: 0
        onConfigChanged("Saved $lgCount leagues & $favCount favorite teams from phone!")
        true to buildJsonObject {
            put("ok", true)
            put("leagues", lgCount)
            put("favorites", favCount)
        }.toString()
    }.getOrElse { err ->
        false to buildJsonObject {
            put("ok", false)
            put("error", err.localizedMessage ?: "Save failed")
        }.toString()
    }

    private suspend fun handleEncryptedMobileTransfer(body: String): Pair<Boolean, String> = runCatching {
        val jsonObj = NetworkModule.json.parseToJsonElement(body).jsonObject
        val iv = Base64.decode(jsonObj["iv"]!!.jsonPrimitive.content, Base64.NO_WRAP)
        val data = Base64.decode(jsonObj["data"]!!.jsonPrimitive.content, Base64.NO_WRAP)
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(pairingCode.toByteArray(Charsets.UTF_8))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val plain = String(cipher.doFinal(data), Charsets.UTF_8)
        val payload = NetworkModule.json.decodeFromString<TvTransferPayload>(plain)
        val backup = payload.backup
        container.settingsRepository.replaceFavoriteTeams(backup.favoriteTeams)
        container.settingsRepository.setHiddenLeagues(backup.hiddenLeagueIds.mapNotNull { League.fromId(it) }.toSet())
        container.settingsRepository.setLeagueOrder(backup.leagueOrderIds.mapNotNull { League.fromId(it) })
        container.settingsRepository.setRefreshInterval(com.apexsports.app.domain.model.RefreshInterval.fromSeconds(backup.refreshIntervalSeconds))
        container.settingsRepository.setPreferredRegion(com.apexsports.app.domain.model.PreferredRegion.fromCode(backup.preferredRegionCode))
        container.settingsRepository.setAppTheme(com.apexsports.app.domain.model.AppThemeOption.fromId(backup.themeId))
        if (payload.includeIckxToken && !payload.ickxToken.isNullOrBlank()) {
            container.secureStorage.saveIckxToken(payload.ickxToken)
        }
        val fmt = container.settingsRepository.preferredStreamFormat.first()
        val plCount = backup.playlists.size
        val favCount = backup.favoriteTeams.size
        val lgCount = League.concreteLeagues.size - backup.hiddenLeagueIds.size
        val summary = "Received $plCount playlist(s), $favCount team(s) & $lgCount league(s) from phone! Syncing channels in background…"
        onConfigChanged(summary)
        // Sync playlists in the background so mobile gets an immediate confirmation response!
        scope.launch {
            runCatching {
                container.iptvRepository.mergeRestoredPlaylists(backup.playlists, fmt)
                onConfigChanged("Finished syncing $plCount playlist(s) from phone!")
            }.onFailure { err ->
                onConfigChanged("Sync error from phone transfer: ${err.localizedMessage}")
            }
        }
        true to buildJsonObject {
            put("ok", true)
            put("playlists", plCount)
            put("teams", favCount)
            put("leagues", lgCount)
            put("message", "TV confirmed! Received $plCount playlist(s), $favCount team(s) & $lgCount league(s). Syncing channels on TV now.")
        }.toString()
    }.getOrElse {
        false to buildJsonObject {
            put("ok", false)
            put("error", "Invalid pairing code or payload. Check the 6-digit code shown on your TV.")
        }.toString()
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split("&").firstNotNullOfOrNull { pair ->
            val k = pair.substringBefore("=")
            if (k == key) URLDecoder.decode(pair.substringAfter("=", ""), "UTF-8") else null
        }
    }

    private fun getLocalIpAddress(): String = runCatching {
        val ifs = NetworkInterface.getNetworkInterfaces()
        while (ifs.hasMoreElements()) {
            val nif = ifs.nextElement()
            if (!nif.isUp || nif.isLoopback) continue
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val a = addrs.nextElement()
                if (a is Inet4Address && !a.isLoopbackAddress) return@runCatching a.hostAddress ?: continue
            }
        }
        "127.0.0.1"
    }.getOrDefault("127.0.0.1")

    private fun writeHtml(socket: Socket, html: String) = writeRaw(socket, 200, "text/html; charset=utf-8", html)
    private fun writeJson(socket: Socket, code: Int, json: String) = writeRaw(socket, code, "application/json; charset=utf-8", json)

    private fun writeRaw(socket: Socket, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = if (code in 200..299) "OK" else "Error"
        val header = "HTTP/1.1 $code $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(header.toByteArray(Charsets.UTF_8))
            write(bytes)
            flush()
        }
    }

    private fun generateCode(): String = (100000 + SecureRandom().nextInt(900000)).toString()

    // Polished 5-step mobile-first QR Setup Wizard matching approved mockups
    private fun buildSetupWizardHtml(): String = """
<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>Benny's Matches TV Setup</title>
<style>
*{box-sizing:border-box}
html,body{margin:0;padding:0;min-height:100%;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,system-ui,sans-serif;color:#f5f7f6;background:linear-gradient(180deg,#0f3c28 0%,#082016 52%,#040d09 100%) fixed}
.wrap{max-width:460px;margin:0 auto;padding:18px 16px 36px}
.hdr{display:flex;align-items:center;justify-content:space-between;margin-bottom:14px}
.brand{display:flex;align-items:center;gap:10px}
.logo{width:34px;height:34px;border-radius:10px;background:#fff;color:#082419;display:flex;align-items:center;justify-content:center;font-weight:900;font-size:17px}
.bname{font-size:15px;font-weight:800;letter-spacing:-0.2px}
.paired{padding:4px 10px;border-radius:14px;font-size:11px;font-weight:800;background:rgba(52,211,153,0.18);color:#5be37d;border:1px solid rgba(52,211,153,0.35)}
.progressBar{display:flex;gap:6px;margin-bottom:16px}
.pdot{flex:1;height:4px;border-radius:3px;background:rgba(255,255,255,0.14);transition:background .25s ease}
.pdot.active{background:#f6dc90}
.pdot.done{background:#5be37d}
.card{background:rgba(14,38,27,0.86);border:1px solid rgba(255,255,255,0.12);border-radius:20px;padding:18px;margin-bottom:12px}
h1{font-size:21px;font-weight:800;margin:0 0 6px;letter-spacing:-0.3px}
h2{font-size:15px;font-weight:800;margin:0 0 6px}
.sub{color:rgba(255,255,255,0.68);font-size:13px;line-height:1.45;margin:0}
.srcCard{display:flex;align-items:center;gap:12px;padding:14px;border-radius:16px;background:rgba(0,0,0,0.28);border:1px solid rgba(255,255,255,0.14);margin-top:10px;cursor:pointer}
.srcCard.rec{border-color:rgba(246,220,144,0.55)}
.srcIcon{width:42px;height:42px;border-radius:12px;display:flex;align-items:center;justify-content:center;font-weight:900;font-size:12px;flex-shrink:0}
.srcIcon.gold{background:#f6dc90;color:#082419}
.srcIcon.ghost{background:rgba(255,255,255,0.12);color:#fff}
.tabs{display:flex;gap:6px;background:rgba(0,0,0,0.34);padding:4px;border-radius:24px;margin-bottom:12px}
.tab{flex:1;padding:9px;border-radius:20px;text-align:center;font-size:13px;font-weight:700;color:rgba(255,255,255,0.68);cursor:pointer}
.tab.active{background:#fff;color:#082419}
label{display:block;font-size:11.5px;font-weight:700;color:rgba(255,255,255,0.72);margin:10px 0 4px}
.fieldRow{display:flex;align-items:center;gap:6px;background:rgba(0,0,0,0.36);border:1px solid rgba(255,255,255,0.16);border-radius:12px;padding:0 8px 0 12px}
.fieldRow input{flex:1;background:transparent;border:0;color:#fff;font-size:14.5px;padding:12px 0;outline:none;min-width:0}
.miniBtn{padding:5px 9px;border:0;border-radius:8px;background:rgba(246,220,144,0.2);color:#f6dc90;font-size:11px;font-weight:800;cursor:pointer;white-space:nowrap}
.miniBtn.ghost{background:rgba(255,255,255,0.12);color:rgba(255,255,255,0.85)}
input.solo,select{width:100%;background:rgba(0,0,0,0.36);border:1px solid rgba(255,255,255,0.16);border-radius:12px;color:#fff;font-size:14px;padding:11px 12px;outline:none}
button.primary{width:100%;margin-top:14px;padding:13.5px;border:0;border-radius:24px;background:#f6dc90;color:#082419;font-weight:800;font-size:14.5px;cursor:pointer;display:block;text-align:center;text-decoration:none}
button.primary:disabled{opacity:.55;cursor:not-allowed}
a.primary{width:100%;margin-top:12px;padding:13.5px;border:0;border-radius:24px;background:#f6dc90;color:#082419;font-weight:800;font-size:14.5px;cursor:pointer;display:block;text-align:center;text-decoration:none}
button.secondary{width:100%;margin-top:8px;padding:11px;border:1px solid rgba(255,255,255,0.16);border-radius:22px;background:rgba(255,255,255,0.08);color:#fff;font-weight:700;font-size:13px;cursor:pointer}
button.danger{padding:5px 10px;border:1px solid rgba(255,95,86,0.5);border-radius:10px;background:rgba(255,69,58,0.16);color:#ff8a84;font-weight:700;font-size:11.5px;cursor:pointer}
.banner{padding:11px 13px;border-radius:12px;font-size:12.5px;font-weight:700;margin-top:10px}
.banner.ok{background:rgba(52,211,153,0.16);border:1px solid rgba(52,211,153,0.45);color:#7dff9b}
.banner.err{background:rgba(255,69,58,0.18);border:1px solid rgba(255,69,58,0.45);color:#ff9e98}
.ringWrap{display:flex;justify-content:center;padding:10px 0 6px}
.chkList{background:rgba(0,0,0,0.26);border:1px solid rgba(255,255,255,0.1);border-radius:14px;padding:12px 14px;font-size:12.5px;display:flex;flex-direction:column;gap:9px;margin-top:10px}
.chkRow{display:flex;align-items:center;justify-content:space-between;gap:8px}
.pbar{width:100%;height:7px;border-radius:5px;background:rgba(255,255,255,0.12);overflow:hidden;margin-top:6px}
.pfill{height:100%;background:#f6dc90;width:0%;transition:width .25s ease}
.chips{display:flex;flex-wrap:wrap;gap:7px;margin-top:8px}
.chip{padding:7px 12px;border-radius:20px;border:1px solid rgba(255,255,255,0.16);background:rgba(0,0,0,0.28);color:rgba(255,255,255,0.82);font-size:12px;font-weight:700;cursor:pointer}
.chip.on{background:#f6dc90;color:#082419;border-color:#f6dc90}
.rowItem{display:flex;justify-content:space-between;align-items:center;padding:9px 11px;border-radius:12px;background:rgba(0,0,0,0.26);border:1px solid rgba(255,255,255,0.08);margin-top:6px;gap:8px;font-size:12.5px}
.followBtn{padding:5px 11px;border-radius:14px;border:0;font-weight:800;font-size:11.5px;background:rgba(255,255,255,0.14);color:#fff;cursor:pointer;white-space:nowrap}
.followBtn.on{background:#f6dc90;color:#082419}
.sumRow{display:flex;justify-content:space-between;font-size:13px;padding:7px 0;border-bottom:1px solid rgba(255,255,255,0.08)}
.sumRow:last-child{border-bottom:0}
.doneBadge{width:64px;height:64px;border-radius:50%;background:rgba(52,211,153,0.2);border:2px solid #5be37d;color:#5be37d;font-size:30px;font-weight:900;display:flex;align-items:center;justify-content:center;margin:8px auto 12px}
.topNav{display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;font-size:12px}
.backLink{background:transparent;border:0;color:rgba(255,255,255,0.78);font-weight:700;font-size:12.5px;cursor:pointer;padding:0}
.note{font-size:11px;color:rgba(255,255,255,0.52);text-align:center;margin-top:10px}
.hidden{display:none}
</style></head><body>
<div class="wrap">
  <div class="hdr">
    <div class="brand"><div class="logo">B</div><span class="bname">Benny's TV Setup</span></div>
    <span class="paired">● Paired</span>
  </div>
  <div class="progressBar">
    <div id="d1" class="pdot active"></div>
    <div id="d2" class="pdot"></div>
    <div id="d3" class="pdot"></div>
    <div id="d4" class="pdot"></div>
  </div>

  <!-- STEP 1: WELCOME & SOURCE -->
  <div id="step1" class="card">
    <h1>Connect your IPTV playlist</h1>
    <p class="sub">Type or paste easily on your phone — everything transfers straight to your TV over local Wi-Fi.</p>
    <div id="pickXtream" class="srcCard rec">
      <div class="srcIcon gold">XC</div>
      <div style="flex:1;min-width:0"><div style="font-size:14px;font-weight:800">Xtream Codes</div><div style="font-size:11.5px;color:rgba(255,255,255,0.65)">Server URL, username & password (Recommended)</div></div>
      <span style="color:#f6dc90;font-size:20px;font-weight:800">›</span>
    </div>
    <div id="pickM3u" class="srcCard">
      <div class="srcIcon ghost">M3U</div>
      <div style="flex:1;min-width:0"><div style="font-size:14px;font-weight:800">M3U / M3U8 URL</div><div style="font-size:11.5px;color:rgba(255,255,255,0.65)">Direct playlist link + optional EPG guide</div></div>
      <span style="opacity:0.65;font-size:20px">›</span>
    </div>
    <button id="skipToLeagues" class="secondary" style="margin-top:14px">Skip to Leagues & Teams →</button>
    <div id="s1msg" class="banner hidden"></div>
    <div id="existingBox" class="hidden" style="margin-top:16px;padding-top:12px;border-top:1px solid rgba(255,255,255,0.1)">
      <div style="font-size:11px;font-weight:800;letter-spacing:0.6px;color:rgba(255,255,255,0.55);margin-bottom:4px">CURRENT TV PLAYLISTS</div>
      <div id="existingList"></div>
    </div>
    <div class="note">Stays on your TV • No cloud account required</div>
  </div>

  <!-- STEP 2: PASTE-FRIENDLY CREDENTIAL FORM -->
  <div id="step2" class="card hidden">
    <div class="topNav">
      <button id="backToWelcome" class="backLink">‹ Back</button>
      <span style="color:#f6dc90;font-weight:800">Step 1 of 3</span>
    </div>
    <div class="tabs">
      <div id="tX" class="tab active">Xtream Codes</div>
      <div id="tM" class="tab">M3U URL</div>
    </div>
    <label>Playlist Name</label>
    <input id="plName" class="solo" placeholder="Main IPTV" value="Main IPTV">
    <div id="xtreamFields">
      <label>Server URL</label>
      <div class="fieldRow"><input id="server" placeholder="http://provider.tv:8080" autocomplete="off"><button type="button" class="miniBtn" data-paste="server">Paste</button></div>
      <label>Username</label>
      <div class="fieldRow"><input id="user" placeholder="Username" autocomplete="off"><button type="button" class="miniBtn" data-paste="user">Paste</button></div>
      <label>Password</label>
      <div class="fieldRow"><input id="pass" type="password" placeholder="Password" autocomplete="off"><button type="button" id="togglePw" class="miniBtn ghost">Show</button></div>
    </div>
    <div id="m3uFields" class="hidden">
      <label>M3U / M3U8 URL</label>
      <div class="fieldRow"><input id="m3uUrl" placeholder="https://example.com/playlist.m3u8" autocomplete="off"><button type="button" class="miniBtn" data-paste="m3uUrl">Paste</button></div>
      <label>Custom EPG Guide URL (optional)</label>
      <div class="fieldRow"><input id="epgUrl" placeholder="https://example.com/epg.xml.gz" autocomplete="off"><button type="button" class="miniBtn" data-paste="epgUrl">Paste</button></div>
    </div>
    <button id="connectBtn" class="primary">Test & Connect to TV →</button>
    <div id="s2msg" class="banner hidden"></div>
    <div class="note">Auto-cleans extra spaces & missing http://</div>
  </div>

  <!-- STEP 3: LIVE IMPORT PROGRESS -->
  <div id="step3" class="card hidden">
    <div class="topNav">
      <span id="pTopStatus" style="font-weight:700;color:rgba(255,255,255,0.75)">Syncing to TV…</span>
      <span id="pTopPct" style="color:#f6dc90;font-weight:800">0%</span>
    </div>
    <div class="ringWrap">
      <svg width="112" height="112" viewBox="0 0 112 112">
        <circle cx="56" cy="56" r="46" stroke="rgba(255,255,255,0.12)" stroke-width="9" fill="none"/>
        <circle id="ringArc" cx="56" cy="56" r="46" stroke="#f6dc90" stroke-width="9" fill="none" stroke-linecap="round"
          stroke-dasharray="289" stroke-dashoffset="289" transform="rotate(-90 56 56)"/>
        <text id="ringTxt" x="56" y="57" text-anchor="middle" fill="#ffffff" font-size="22" font-weight="900">0%</text>
        <text id="ringSub" x="56" y="73" text-anchor="middle" fill="rgba(255,255,255,0.65)" font-size="10">Starting</text>
      </svg>
    </div>
    <div class="chkList">
      <div class="chkRow"><span id="chkConn">○ Connecting to provider</span><span id="chkConnTag" style="opacity:.6"></span></div>
      <div class="chkRow"><span id="chkCh">○ Importing channels</span><span id="chkChTag" style="color:#f6dc90;font-weight:800"></span></div>
      <div class="pbar"><div id="pFill" class="pfill"></div></div>
      <div class="chkRow"><span id="chkEpg">○ TV Guide (EPG)</span><span id="chkEpgTag" style="opacity:.6"></span></div>
    </div>
    <div id="pDetail" class="note"></div>
    <div id="s3msg" class="banner hidden"></div>
    <button id="continueLeaguesBtn" class="secondary">Continue to Leagues & Teams →</button>
  </div>

  <!-- STEP 4: LEAGUES & FAVORITE TEAMS -->
  <div id="step4" class="card hidden">
    <div class="topNav">
      <span style="font-weight:800;font-size:15px">Personalize TV</span>
      <span style="color:#f6dc90;font-weight:800">Step 3 of 3</span>
    </div>
    <div id="s4banner" class="banner ok hidden"></div>
    <h2 style="margin-top:10px">Pick Your Leagues <span id="lgCount" style="opacity:.55;font-weight:600;font-size:12px"></span></h2>
    <p class="sub">Selected leagues appear in your TV sidebar.</p>
    <div id="leagueChips" class="chips"></div>
    <h2 style="margin-top:16px">Follow Favorite Teams</h2>
    <select id="teamLeague"></select>
    <input id="teamSearch" class="solo" placeholder="Search teams…" style="margin-top:8px">
    <div id="teamList" style="max-height:230px;overflow:auto;margin-top:6px"></div>
    <button id="saveBtn" class="primary">Save & Finish on TV →</button>
    <div id="s4msg" class="banner hidden"></div>
  </div>

  <!-- STEP 5: ALL SET & REMOTE HANDOFF -->
  <div id="step5" class="card hidden">
    <div class="doneBadge">✓</div>
    <h1 style="text-align:center">You're all set!</h1>
    <p class="sub" style="text-align:center;margin-bottom:14px">Your TV updated instantly with your playlist, leagues, and favorite teams.</p>
    <div style="background:rgba(0,0,0,0.28);border:1px solid rgba(255,255,255,0.1);border-radius:14px;padding:12px 14px">
      <div class="sumRow"><span style="opacity:.65">Playlist</span><strong id="sumPl">—</strong></div>
      <div class="sumRow"><span style="opacity:.65">Channels</span><strong id="sumCh">—</strong></div>
      <div class="sumRow"><span style="opacity:.65">Leagues</span><strong id="sumLg">—</strong></div>
      <div class="sumRow"><span style="opacity:.65">Favorite Teams</span><strong id="sumFav">—</strong></div>
    </div>
    <a href="/watch" class="primary">Open Web Remote</a>
    <button id="addAnotherBtn" class="secondary">+ Add Another Playlist</button>
    <div class="note">Optional: Add ICKX / Boxerbook API keys anytime in TV Settings.</div>
  </div>
</div>

<script>
(function(){
  var mode='xtream', leagues=[], enabled=new Set(), teams=[], favs=new Map(), pollTimer=null;
  var lastAddedName='', lastAddedChannels=0;
  function el(id){return document.getElementById(id);}
  function show(node){node.classList.remove('hidden');}
  function hide(node){node.classList.add('hidden');}
  function setBanner(node,cls,txt){node.className='banner '+cls; node.textContent=txt;}
  function setStep(num){
    ['step1','step2','step3','step4','step5'].forEach(function(id,i){
      if(i+1===num) show(el(id)); else hide(el(id));
    });
    ['d1','d2','d3','d4'].forEach(function(id,i){
      var stepIdx=i+1;
      el(id).className='pdot'+(num>=5 || stepIdx<num ? ' done' : (stepIdx===num ? ' active' : ''));
    });
  }
  function setRing(pct, sub){
    var p=Math.max(0,Math.min(100,Math.round(pct)));
    el('ringArc').setAttribute('stroke-dashoffset', String(289 - (289*p/100)));
    el('ringTxt').textContent=p+'%';
    el('pTopPct').textContent=p+'%';
    el('pFill').style.width=p+'%';
    if(sub) el('ringSub').textContent=sub;
  }
  function stopPoll(){if(pollTimer){clearInterval(pollTimer);pollTimer=null;}}
  function setMode(m){
    mode=m;
    el('tX').className='tab'+(m==='xtream'?' active':'');
    el('tM').className='tab'+(m==='m3u'?' active':'');
    if(m==='xtream'){show(el('xtreamFields'));hide(el('m3uFields'));}
    else{hide(el('xtreamFields'));show(el('m3uFields'));}
  }
  el('pickXtream').addEventListener('click',function(){setMode('xtream');setStep(2);});
  el('pickM3u').addEventListener('click',function(){setMode('m3u');setStep(2);});
  el('skipToLeagues').addEventListener('click',function(){openStep4(null);});
  el('backToWelcome').addEventListener('click',function(){setStep(1);refreshExisting();});
  el('tX').addEventListener('click',function(){setMode('xtream');});
  el('tM').addEventListener('click',function(){setMode('m3u');});
  el('connectBtn').addEventListener('click',submitPlaylist);
  el('continueLeaguesBtn').addEventListener('click',function(){stopPoll();openStep4(lastAddedName?('Added "'+lastAddedName+'" ('+lastAddedChannels+' ch).'):null);});
  el('teamLeague').addEventListener('change',loadTeams);
  el('teamSearch').addEventListener('input',renderTeams);
  el('saveBtn').addEventListener('click',savePrefs);
  el('addAnotherBtn').addEventListener('click',function(){setStep(2);});
  el('togglePw').addEventListener('click',function(){
    var inp=el('pass'); var showPw=inp.type==='password';
    inp.type=showPw?'text':'password'; el('togglePw').textContent=showPw?'Hide':'Show';
  });
  document.querySelectorAll('[data-paste]').forEach(function(btn){
    btn.addEventListener('click',async function(){
      var target=el(btn.getAttribute('data-paste'));
      try{
        var txt=await navigator.clipboard.readText();
        if(txt){target.value=txt.trim();}
      }catch(e){
        target.focus();
      }
    });
  });

  function startPoll(){
    stopPoll();
    pollTimer=setInterval(async function(){
      try{
        var r=await fetch('/api/setup/progress');
        var p=await r.json();
        if(p.active){
          var pct=(typeof p.percent==='number')?p.percent:45;
          setRing(pct, 'Importing');
          el('chkConn').textContent='✓ Connected to provider';
          el('chkCh').textContent='● '+(p.label||'Importing channels');
          el('chkChTag').textContent=pct+'%';
          el('pDetail').textContent=p.detail||'';
        }
      }catch(e){}
    },750);
  }

  async function refreshExisting(){
    try{
      var r=await fetch('/api/setup/state');
      var d=await r.json();
      var list=d.playlists||[];
      if(!list.length){hide(el('existingBox'));return;}
      show(el('existingBox'));
      var box=el('existingList'); box.innerHTML='';
      list.forEach(function(pl){
        var row=document.createElement('div'); row.className='rowItem';
        var info=document.createElement('span'); info.textContent=pl.name+' ('+pl.channels+' ch)';
        var del=document.createElement('button'); del.className='danger'; del.textContent='Delete';
        del.addEventListener('click',async function(){
          if(!confirm('Delete "'+pl.name+'" from TV?')) return;
          del.disabled=true;
          try{
            var dr=await fetch('/api/setup/playlist/delete',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({id:pl.id})});
            var dd=await dr.json();
            if(dd.ok){setBanner(el('s1msg'),'ok','Deleted "'+dd.name+'" from TV.');refreshExisting();}
            else setBanner(el('s1msg'),'err',dd.error||'Delete failed');
          }catch(err){setBanner(el('s1msg'),'err',err.message);}
        });
        row.appendChild(info); row.appendChild(del); box.appendChild(row);
      });
    }catch(e){}
  }

  async function submitPlaylist(){
    hide(el('s2msg'));
    var name=(el('plName').value||'Main IPTV').trim();
    var body;
    if(mode==='xtream'){
      var srv=(el('server').value||'').trim();
      if(srv && !/^https?:\/\//i.test(srv)) srv='http://'+srv;
      body={type:'xtream',name:name,server:srv,username:(el('user').value||'').trim(),password:(el('pass').value||'').trim()};
    } else {
      var u=(el('m3uUrl').value||'').trim();
      if(u && !/^https?:\/\//i.test(u)) u='http://'+u;
      body={type:'m3u',name:name,url:u,epgUrl:(el('epgUrl').value||'').trim()};
    }
    setStep(3);
    hide(el('s3msg'));
    el('pTopStatus').textContent='Connecting to provider…';
    el('chkConn').textContent='● Connecting to provider';
    el('chkCh').textContent='○ Importing channels';
    el('chkChTag').textContent='';
    el('chkEpg').textContent='○ TV Guide (EPG)';
    el('pDetail').textContent='';
    setRing(12,'Connecting');
    startPoll();
    try{
      var r=await fetch('/api/setup/playlist',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
      var text=await r.text();
      var d; try{d=JSON.parse(text);}catch(pe){throw new Error('Unexpected response from TV');}
      stopPoll();
      if(r.ok && d.ok){
        lastAddedName=d.name||name; lastAddedChannels=d.channels||0;
        setRing(100,'Done');
        el('pTopStatus').textContent='Playlist imported!';
        el('chkConn').textContent='✓ Connected to provider';
        el('chkCh').textContent='✓ Saved '+lastAddedChannels+' channels';
        el('chkChTag').textContent='100%';
        el('chkEpg').textContent=d.epgScheduled?'● Updating EPG in background':'✓ Ready';
        setTimeout(function(){
          openStep4('✓ Added "'+lastAddedName+'" ('+lastAddedChannels+' channels)');
        },800);
      } else {
        setStep(2);
        setBanner(el('s2msg'),'err',d.error||('HTTP '+r.status+' failed'));
      }
    }catch(err){
      stopPoll();
      setStep(2);
      setBanner(el('s2msg'),'err','Connection error: '+(err.message||err));
    }
  }

  async function openStep4(confirmText){
    setStep(4);
    hide(el('s4msg'));
    if(confirmText) setBanner(el('s4banner'),'ok',confirmText); else hide(el('s4banner'));
    try{
      var r=await fetch('/api/setup/state');
      var d=await r.json();
      if(!lastAddedName && d.playlists && d.playlists.length){
        lastAddedName=d.playlists[0].name; lastAddedChannels=d.playlists[0].channels;
      }
      leagues=d.leagues||[];
      enabled=new Set(leagues.filter(function(l){return l.enabled;}).map(function(l){return l.id;}));
      favs=new Map();
      (d.favorites||[]).forEach(function(f){favs.set(f.key,f);});
      renderLeagues();
      var sel=el('teamLeague'); sel.innerHTML='';
      leagues.forEach(function(l){
        var opt=document.createElement('option'); opt.value=l.id; opt.textContent=l.label+' — '+l.fullName; sel.appendChild(opt);
      });
      await loadTeams();
    }catch(err){
      setBanner(el('s4msg'),'err','Could not load leagues from TV');
    }
  }

  function renderLeagues(){
    var box=el('leagueChips'); box.innerHTML='';
    el('lgCount').textContent='('+enabled.size+' selected)';
    leagues.forEach(function(l){
      var on=enabled.has(l.id);
      var chip=document.createElement('div');
      chip.className='chip'+(on?' on':'');
      chip.textContent=(on?'✓ ':'')+l.label;
      chip.addEventListener('click',function(){
        if(enabled.has(l.id)) enabled.delete(l.id); else enabled.add(l.id);
        renderLeagues();
      });
      box.appendChild(chip);
    });
  }

  async function loadTeams(){
    var lg=el('teamLeague').value;
    el('teamList').innerHTML='<p class="sub" style="margin-top:8px">Loading teams…</p>';
    try{
      var r=await fetch('/api/setup/teams?league='+encodeURIComponent(lg));
      teams=await r.json();
      renderTeams();
    }catch(err){
      el('teamList').innerHTML='<p class="sub">Could not load teams right now.</p>';
    }
  }

  function renderTeams(){
    var q=(el('teamSearch').value||'').toLowerCase(), lg=el('teamLeague').value;
    var box=el('teamList'); box.innerHTML='';
    var filtered=teams.filter(function(t){return !q||t.name.toLowerCase().includes(q)||t.abbrev.toLowerCase().includes(q);}).slice(0,45);
    if(!filtered.length){box.innerHTML='<p class="sub" style="margin-top:8px">No teams found.</p>';return;}
    filtered.forEach(function(t){
      var k=lg+':'+t.id; var on=favs.has(k);
      var row=document.createElement('div'); row.className='rowItem';
      var lbl=document.createElement('span'); lbl.textContent=t.name;
      var btn=document.createElement('button'); btn.className='followBtn'+(on?' on':''); btn.textContent=on?'★ Followed':'☆ Follow';
      btn.addEventListener('click',function(){
        if(favs.has(k)) favs.delete(k);
        else favs.set(k,{key:k,leagueId:lg,id:t.id,name:t.name,abbrev:t.abbrev,logo:t.logo,color:t.color});
        renderTeams();
      });
      row.appendChild(lbl); row.appendChild(btn); box.appendChild(row);
    });
  }

  async function savePrefs(){
    el('saveBtn').disabled=true; el('saveBtn').textContent='Saving to TV…';
    hide(el('s4msg'));
    try{
      var r=await fetch('/api/setup/prefs',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({enabledLeagueIds:Array.from(enabled),favoriteTeams:Array.from(favs.values())})});
      var d=await r.json();
      if(r.ok && d.ok){
        el('sumPl').textContent=lastAddedName||'—';
        el('sumCh').textContent=lastAddedChannels?String(lastAddedChannels):'Ready';
        el('sumLg').textContent=d.leagues+' enabled';
        el('sumFav').textContent=d.favorites+' followed';
        setStep(5);
      } else {
        setBanner(el('s4msg'),'err',d.error||'Save failed');
      }
    }catch(err){
      setBanner(el('s4msg'),'err','Network error: '+(err.message||err));
    } finally {
      el('saveBtn').disabled=false; el('saveBtn').textContent='Save & Finish on TV →';
    }
  }

  refreshExisting();
})();
</script></body></html>
""".trimIndent()

    // Emerald-to-black mobile-first Web Remote (/watch) matching the user's reference screenshot!
    private fun buildWebRemoteHtml(): String = """
<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>Web Remote · Benny's Matches TV</title>
<style>
*{box-sizing:border-box}
html,body{margin:0;padding:0;min-height:100%;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,system-ui,sans-serif;color:#f5f7f6;background:linear-gradient(180deg,#155c39 0%,#0f4028 28%,#0a2618 65%,#050d09 100%) fixed}
.wrap{max-width:480px;margin:0 auto;padding:20px 16px 40px}
.hdr{display:flex;align-items:center;gap:12px;margin-bottom:6px}
.hdrIcon{width:42px;height:42px;border-radius:12px;background:rgba(0,0,0,0.45);border:1px solid rgba(255,255,255,0.12);display:flex;align-items:center;justify-content:center;font-size:22px;flex-shrink:0}
h1{font-size:22px;font-weight:800;margin:0;letter-spacing:-0.3px}
.sub{color:rgba(255,255,255,0.68);font-size:13.5px;margin:6px 0 18px}
.pills{display:flex;gap:10px;margin-bottom:20px}
.pill{padding:10px 18px;border-radius:22px;font-size:14px;font-weight:700;border:0;cursor:pointer;background:rgba(255,255,255,0.14);color:#e8f3ec;transition:background .15s,color .15s}
.pill.on{background:#fff;color:#0b1a12}
.lgHdr{display:flex;align-items:center;gap:9px;margin:20px 2px 10px}
.lgHdr img{width:22px;height:22px;object-fit:contain}
.lgHdr span{font-size:16px;font-weight:700;color:rgba(255,255,255,0.92);letter-spacing:0.2px}
.card{display:flex;align-items:center;justify-content:space-between;gap:12px;background:rgba(255,255,255,0.08);border:1px solid rgba(255,255,255,0.10);border-radius:18px;padding:15px 16px;margin-bottom:11px;cursor:pointer;backdrop-filter:blur(6px);-webkit-backdrop-filter:blur(6px);transition:transform .12s,background .12s}
.card:active{transform:scale(0.985);background:rgba(255,255,255,0.14)}
.teams{flex:1;min-width:0;display:flex;flex-direction:column;gap:11px}
.trow{display:flex;align-items:center;justify-content:space-between;gap:10px}
.tleft{display:flex;align-items:center;gap:11px;min-width:0}
.tleft img{width:28px;height:28px;object-fit:contain;flex-shrink:0}
.tph{width:28px;height:28px;border-radius:50%;background:rgba(255,255,255,0.12);flex-shrink:0}
.tname{font-size:16px;font-weight:700;color:#fff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.tscore{font-size:20px;font-weight:800;font-variant-numeric:tabular-nums;color:#fff;min-width:34px;text-align:right}
.status{width:84px;flex-shrink:0;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;gap:5px}
.liveBadge{background:#ff3b30;color:#fff;font-size:10.5px;font-weight:800;letter-spacing:0.6px;padding:3px 9px;border-radius:6px}
.clock{font-size:12.5px;font-weight:700;color:#ff9f5a;font-variant-numeric:tabular-nums}
.finalTxt{font-size:13px;font-weight:700;color:rgba(255,255,255,0.58)}
.favStar{color:#ffd60a;margin-right:3px}
.upTxt{font-size:12.5px;font-weight:700;color:rgba(255,255,255,0.8)}
.empty{text-align:center;color:rgba(255,255,255,0.65);padding:34px 12px;font-size:14px}
.toast{position:fixed;bottom:20px;left:50%;transform:translateX(-50%);background:#143a24;border:1px solid #30d158;color:#9dffb3;padding:11px 16px;border-radius:12px;font-size:13px;font-weight:700;box-shadow:0 8px 28px rgba(0,0,0,0.45);z-index:50;max-width:90vw;text-align:center}
.hidden{display:none}
.overlay{position:fixed;inset:0;background:rgba(0,0,0,0.68);z-index:40;display:flex;align-items:flex-end;justify-content:center}
.sheet{width:100%;max-width:480px;max-height:78vh;overflow:auto;background:#0e1e15;border-top-left-radius:22px;border-top-right-radius:22px;border:1px solid rgba(255,255,255,0.14);padding:18px 16px 26px}
.sheetHdr{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:12px}
.sheetHdr h2{margin:0;font-size:17px;font-weight:800}
.closeBtn{background:rgba(255,255,255,0.12);border:0;color:#fff;border-radius:10px;padding:7px 12px;font-weight:700;cursor:pointer}
.chRow{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:12px 13px;border-radius:14px;background:rgba(255,255,255,0.07);border:1px solid rgba(255,255,255,0.09);margin-bottom:8px;cursor:pointer}
.chRow:active{background:rgba(255,255,255,0.14)}
.chName{font-size:14.5px;font-weight:700;color:#fff}
.chMeta{font-size:11.5px;color:rgba(255,255,255,0.6);margin-top:2px}
.playPill{background:#fff;color:#08160e;font-size:12px;font-weight:800;padding:7px 13px;border-radius:10px;flex-shrink:0}
.qbadge{font-size:10px;font-weight:800;padding:2px 6px;border-radius:5px;background:rgba(48,209,88,0.22);color:#7dff9b;margin-left:6px}
</style></head><body>
<div class="wrap">
  <div class="hdr">
    <div class="hdrIcon">🏆</div>
    <h1>Web Remote · Android TV</h1>
  </div>
  <p class="sub">Pick a game, then a channel: it plays on your TV.</p>
  <div class="pills">
    <button id="pillAll" class="pill on">All Today</button>
    <button id="pillLive" class="pill">Live Now</button>
  </div>
  <div id="content"><p class="empty">Loading games…</p></div>
</div>
<div id="overlay" class="overlay hidden">
  <div class="sheet">
    <div class="sheetHdr">
      <h2 id="sheetTitle">Choose Channel</h2>
      <button id="closeSheet" class="closeBtn">Close</button>
    </div>
    <div id="sheetList"><p class="empty">Finding matched channels…</p></div>
  </div>
</div>
<div id="toast" class="toast hidden"></div>
<script>
(function(){
  var allGames=[], filter='all', toastTimer=null;
  function $(id){return document.getElementById(id);}
  function showToast(msg){
    var t=$('toast'); t.textContent=msg; t.classList.remove('hidden');
    if(toastTimer) clearTimeout(toastTimer);
    toastTimer=setTimeout(function(){t.classList.add('hidden');},3200);
  }
  $('pillAll').addEventListener('click',function(){filter='all';$('pillAll').className='pill on';$('pillLive').className='pill';render();});
  $('pillLive').addEventListener('click',function(){filter='live';$('pillLive').className='pill on';$('pillAll').className='pill';render();});
  $('closeSheet').addEventListener('click',function(){$('overlay').classList.add('hidden');});
  $('overlay').addEventListener('click',function(e){if(e.target===$('overlay')) $('overlay').classList.add('hidden');});

  async function loadGames(){
    try{
      var r=await fetch('/api/watch/games');
      allGames=await r.json();
      render();
    }catch(e){
      $('content').innerHTML='<p class="empty">Could not reach TV. Keep Benny\'s Matches TV open.</p>';
    }
  }

  function makeLogo(url, cls){
    if(!url){var d=document.createElement('div');d.className=cls||'tph';return d;}
    var img=document.createElement('img'); img.src=url; img.loading='lazy';
    img.onerror=function(){img.style.visibility='hidden';};
    return img;
  }

  function render(){
    var box=$('content'); box.innerHTML='';
    var games=filter==='live'?allGames.filter(function(g){return g.live;}):allGames;
    if(!games.length){
      var p=document.createElement('p'); p.className='empty';
      p.textContent=filter==='live'?'No live games right now.':'No games loaded yet — open Home on your TV first.';
      box.appendChild(p); return;
    }
    var lastGroup='';
    games.forEach(function(g){
      var grpKey=(g.live?'L_':'O_')+g.league;
      if(grpKey!==lastGroup){
        lastGroup=grpKey;
        var hdr=document.createElement('div'); hdr.className='lgHdr';
        if(g.leagueLogo){hdr.appendChild(makeLogo(g.leagueLogo,''));}
        var sp=document.createElement('span'); sp.textContent=g.league; hdr.appendChild(sp);
        box.appendChild(hdr);
      }
      var card=document.createElement('div'); card.className='card';
      card.addEventListener('click',function(){openChannels(g);});
      var teams=document.createElement('div'); teams.className='teams';
      [['awayName','awayLogo','awayScore'],['homeName','homeLogo','homeScore']].forEach(function(k){
        var row=document.createElement('div'); row.className='trow';
        var left=document.createElement('div'); left.className='tleft';
        left.appendChild(makeLogo(g[k[1]],'tph'));
        var nm=document.createElement('span'); nm.className='tname'; nm.textContent=g[k[0]];
        left.appendChild(nm); row.appendChild(left);
        if(!g.upcoming){
          var sc=document.createElement('span'); sc.className='tscore'; sc.textContent=g[k[2]]||'0';
          row.appendChild(sc);
        }
        teams.appendChild(row);
      });
      var st=document.createElement('div'); st.className='status';
      if(g.live){
        var b=document.createElement('span'); b.className='liveBadge'; b.textContent='LIVE';
        var c=document.createElement('span'); c.className='clock'; c.textContent=g.clock||'Live';
        st.appendChild(b); st.appendChild(c);
      } else if(g.final){
        var f=document.createElement('span'); f.className='finalTxt';
        if(g.favorite){var star=document.createElement('span');star.className='favStar';star.textContent='★';f.appendChild(star);}
        f.appendChild(document.createTextNode('Final'));
        st.appendChild(f);
      } else {
        var u=document.createElement('span'); u.className='upTxt'; u.textContent=g.clock||'';
        st.appendChild(u);
      }
      card.appendChild(teams); card.appendChild(st);
      box.appendChild(card);
    });
  }

  async function openChannels(game){
    $('sheetTitle').textContent=game.awayName+' vs '+game.homeName;
    var list=$('sheetList'); list.innerHTML='<p class="empty">Finding best channels…</p>';
    $('overlay').classList.remove('hidden');
    try{
      var r=await fetch('/api/watch/channels?compositeKey='+encodeURIComponent(game.compositeKey));
      var d=await r.json();
      list.innerHTML='';
      var chs=d.channels||[];
      if(!chs.length){
        var autoBtn=document.createElement('div'); autoBtn.className='chRow';
        autoBtn.innerHTML='<div><div class="chName">No exact match found</div><div class="chMeta">Try opening this game directly on your TV</div></div>';
        list.appendChild(autoBtn);
        return;
      }
      chs.forEach(function(ch){
        var row=document.createElement('div'); row.className='chRow';
        var info=document.createElement('div'); info.style.minWidth='0';
        var nm=document.createElement('div'); nm.className='chName'; nm.textContent=ch.name;
        if(ch.quality && ch.quality!=='UNKNOWN'){
          var qb=document.createElement('span'); qb.className='qbadge'; qb.textContent=ch.quality;
          nm.appendChild(qb);
        }
        var meta=document.createElement('div'); meta.className='chMeta';
        meta.textContent=(ch.playlist?ch.playlist+' • ':'')+(ch.reason||'Matched');
        info.appendChild(nm); info.appendChild(meta);
        var btn=document.createElement('span'); btn.className='playPill'; btn.textContent='Play';
        row.appendChild(info); row.appendChild(btn);
        row.addEventListener('click',async function(){
          btn.textContent='…';
          try{
            var pr=await fetch('/api/watch',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({compositeKey:game.compositeKey,channelId:ch.id,matchup:game.matchup})});
            if(pr.ok){
              $('overlay').classList.add('hidden');
              showToast('✓ Playing on TV: '+ch.name);
            } else {
              showToast('Could not start channel on TV.');
              btn.textContent='Play';
            }
          }catch(err){showToast('Error: '+err.message); btn.textContent='Play';}
        });
        list.appendChild(row);
      });
    }catch(e){
      list.innerHTML='<p class="empty">Error loading channels.</p>';
    }
  }

  loadGames();
  setInterval(loadGames, 30000);
})();
</script></body></html>
""".trimIndent()
}
