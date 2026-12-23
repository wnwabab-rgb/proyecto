package app.done.dynamic.features.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import app.done.dynamic.BuildConfig
import app.done.dynamic.player.LiveDiagnosticsLog
import app.done.dynamic.player.PlaybackErrorLog
import app.done.dynamic.player.PlaybackUiPrefs
import app.done.dynamic.ui.components.DOneIcon
import app.done.dynamic.ui.stage.StageButton
import app.done.dynamic.ui.stage.StagePopup
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.io.StringWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Detailed local diagnostic logger stored strictly in app-private `filesDir` (NEVER `cacheDir`)
 * with a strict circular size cap (~160 KB / 450 events), crash capture, and a one-tap local
 * Wi-Fi HTTP server + pure-Kotlin QR code so the user can download the full `.txt` report on a phone.
 */
object UserActionTracker {
    private const val MAX_EVENTS = 800
    private const val LOG_FILE = "owntv_activity.log"
    private const val CRASH_FILE = "owntv_last_crash.txt"

    private val lock = Any()
    private val events = ArrayDeque<String>(MAX_EVENTS)
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "owntv-diag").apply { isDaemon = true } }
    private val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    @Volatile private var appContext: Context? = null
    @Volatile private var initialized = false
    @Volatile private var pendingFlush = false
    private val urlCredsRx = Regex("""(https?://)([^/@\s]+@)""", RegexOption.IGNORE_CASE)
    private val querySecretRx = Regex("""([?&](?:password|pass|token|key|username|user)=)([^&\s]+)""", RegexOption.IGNORE_CASE)

    /** Records every TV remote key press cleanly so focus/navigation issues are immediately visible in reports. */
    fun recordKey(keyCode: Int, repeatCount: Int = 0) {
        if (repeatCount > 0) return
        val label = when (keyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_UP -> "UP"
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> "DOWN"
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> "LEFT"
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> "RIGHT"
            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> "OK"
            android.view.KeyEvent.KEYCODE_BACK, android.view.KeyEvent.KEYCODE_ESCAPE -> "BACK"
            android.view.KeyEvent.KEYCODE_CHANNEL_UP -> "CH+"
            android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> "CH-"
            android.view.KeyEvent.KEYCODE_PAGE_UP -> "PG+"
            android.view.KeyEvent.KEYCODE_PAGE_DOWN -> "PG-"
            android.view.KeyEvent.KEYCODE_MENU -> "MENU"
            android.view.KeyEvent.KEYCODE_INFO -> "INFO"
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "PLAY_PAUSE"
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> "PLAY"
            android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> "PAUSE"
            android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "FFWD"
            android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> "RWD"
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> "NEXT"
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "PREV"
            android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_MUTE -> return
            else -> android.view.KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
        }
        record("KEY", label)
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val app = context.applicationContext
            appContext = app
            initialized = true
            runCatching {
                val f = File(app.filesDir, LOG_FILE)
                if (f.exists()) {
                    f.readLines(Charsets.UTF_8).takeLast(MAX_EVENTS).forEach { line ->
                        if (line.isNotBlank()) events.addLast(line)
                    }
                }
            }
            installCrashHandler(app)
            record("SYS", "APP_INIT version=${BuildConfig.VERSION_NAME} sdk=${Build.VERSION.SDK_INT} model=${Build.MANUFACTURER} ${Build.MODEL}")
        }
    }

    private fun installCrashHandler(app: Context) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
                val crashText = "=== CRASH $stamp (thread=${thread.name}) ===\n${sw}\n"
                File(app.filesDir, CRASH_FILE).writeText(crashText.take(24_000), Charsets.UTF_8)
                record("CRASH", "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}")
                flushSync()
            }
            prev?.uncaughtException(thread, throwable)
        }
    }

    fun record(category: String, detail: String) {
        val clean = sanitize(detail).take(320)
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val line = "$ts [$category] $clean"
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(line)
            if (!pendingFlush) {
                pendingFlush = true
                io.execute {
                    runCatching { Thread.sleep(10_000L) }
                    flushSync()
                }
            }
        }
    }

    fun clear() {
        synchronized(lock) { events.clear() }
        val app = appContext ?: return
        io.execute {
            runCatching { File(app.filesDir, LOG_FILE).delete() }
            runCatching { File(app.filesDir, CRASH_FILE).delete() }
        }
    }

    fun eventCount(): Int = synchronized(lock) { events.size }

    fun recentPreview(limit: Int = 10): List<String> = synchronized(lock) {
        events.toList().takeLast(limit).reversed()
    }

    private fun flushSync() {
        val app = appContext ?: return
        val snapshot = synchronized(lock) {
            pendingFlush = false
            events.toList()
        }
        runCatching {
            val target = File(app.filesDir, LOG_FILE)
            val tmp = File(app.filesDir, "$LOG_FILE.tmp")
            tmp.writeText(snapshot.joinToString("\n") + "\n", Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun dirSizeBytes(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child -> total += dirSizeBytes(child) }
        return total
    }

    private fun fmtMb(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

    private fun buildStorageBreakdown(app: Context): String = runCatching {
        val dbFile = app.getDatabasePath("done.db")
        val walFile = File(dbFile.path + "-wal")
        val otvGz = File(app.filesDir, "otv_sidecar_meta_v1.json.gz")
        val otvLegacy = File(app.filesDir, "otv_sidecar_meta_v1.json")
        val otvBytes = (if (otvGz.isFile) otvGz.length() else 0L) + (if (otvLegacy.isFile) otvLegacy.length() else 0L)
        val epgBytes = app.cacheDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("epg_") }
            ?.sumOf { it.length() } ?: 0L
        val imgBytes = dirSizeBytes(File(app.cacheDir, "image_cache"))
        val filesTotal = dirSizeBytes(app.filesDir)
        val cacheTotal = dirSizeBytes(app.cacheDir)
        "db=${fmtMb(if (dbFile.isFile) dbFile.length() else 0L)}, wal=${fmtMb(if (walFile.isFile) walFile.length() else 0L)}, " +
            "otvMeta=${fmtMb(otvBytes)}, epgCache=${fmtMb(epgBytes)}, imgCache=${fmtMb(imgBytes)} | " +
            "filesDir=${fmtMb(filesTotal)}, cacheDir=${fmtMb(cacheTotal)}"
    }.getOrDefault("n/d")

    private fun sanitize(raw: String): String = raw
        .replace(urlCredsRx, "$1***@")
        .replace(querySecretRx, "$1***")
        .replace('\n', ' ')
        .replace('\r', ' ')

    fun buildFullReport(context: Context): String {
        val app = context.applicationContext
        val dm = app.resources.displayMetrics
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sb = StringBuilder(32_768)

        sb.appendLine("========================================================")
        sb.appendLine("D ONE — REPORTE DETALLADO DE ACTIVIDAD Y DIAGNÓSTICO")
        sb.appendLine("Generado: $now")
        sb.appendLine("========================================================")
        sb.appendLine()
        sb.appendLine("[DISPOSITIVO Y PANTALLA]")
        sb.appendLine("  App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        sb.appendLine("  Equipo: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE} / ${Build.HARDWARE})")
        sb.appendLine("  Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | ABI: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
        sb.appendLine("  Pantalla física: ${dm.widthPixels}x${dm.heightPixels} px | density=${dm.density} (${dm.densityDpi} dpi)")
        sb.appendLine("  Pantalla útil: ${(dm.widthPixels / dm.density).toInt()}x${(dm.heightPixels / dm.density).toInt()} dp")
        sb.appendLine("  RAM sistema: ${mem.availMem / (1024 * 1024)} MB libre / ${mem.totalMem / (1024 * 1024)} MB total (lowMem=${mem.lowMemory})")
        val rt = Runtime.getRuntime()
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val heapMaxMb = rt.maxMemory() / (1024 * 1024)
        val pssInfo = runCatching {
            val dmi = android.os.Debug.MemoryInfo()
            android.os.Debug.getMemoryInfo(dmi)
            "PSS total=${dmi.totalPss / 1024} MB (dalvik=${dmi.dalvikPss / 1024} MB, native=${dmi.nativePss / 1024} MB, other=${dmi.otherPss / 1024} MB)"
        }.getOrDefault("PSS n/d")
        sb.appendLine("  RAM proceso D ONE: $pssInfo | Java Heap=${heapUsedMb}/${heapMaxMb} MB")
        sb.appendLine("  Almacenamiento D ONE: ${buildStorageBreakdown(app)}")
        sb.appendLine("  Safe Area TV: ${PlaybackUiPrefs.tvSafeAreaPct.value}% | Modo: ${if (PlaybackUiPrefs.advancedSettingsMode.value) "Avanzado" else "Estándar"}")
        sb.appendLine("  Audio Decoder: ${PlaybackUiPrefs.audioDecoderMode.value.displayName} | Regla es-419: ${PlaybackUiPrefs.smartLatamAudioSubs.value}")
        sb.appendLine("  Barra TV/EPG: ${PlaybackUiPrefs.liveBarPosition.value.displayName} | Vista EPG: ${PlaybackUiPrefs.epgViewMode.value.displayName}")
        sb.appendLine("  Almacenamiento reporte: filesDir (fuera de cacheDir)")
        runCatching {
            val koin = org.koin.core.context.GlobalContext.getOrNull()
            if (koin != null) {
                val epgStore = koin.get<app.done.dynamic.core.epg.EpgSourceStore>()
                val sourceDao = koin.get<app.done.dynamic.core.database.dao.SourceDao>()
                val epgDao = koin.get<app.done.dynamic.core.database.dao.EpgDao>()
                val summary = kotlinx.coroutines.runBlocking {
                    val srcs = sourceDao.getAllOnce()
                    val epgs = epgStore.getAll()
                    val progs = if (epgs.isEmpty()) 0 else epgDao.countForSources(epgs.map { it.id })
                    val withEpgUrl = srcs.count { !it.epgUrl.isNullOrBlank() }
                    val errs = epgs.mapNotNull { it.lastError?.takeIf { e -> e.isNotBlank() } }.distinct().take(2)
                    "fuentes=${srcs.size} (con url-tvg=$withEpgUrl) | feedsEPG=${epgs.size} | programas=$progs" +
                        (if (errs.isNotEmpty()) " | err=${errs.joinToString("; ")}" else "")
                }
                sb.appendLine("  Estado EPG: $summary")
            }
        }
        sb.appendLine()

        val crashFile = File(app.filesDir, CRASH_FILE)
        if (crashFile.exists()) {
            sb.appendLine("[ÚLTIMO CIERRE INESPERADO (CRASH)]")
            sb.appendLine(runCatching { crashFile.readText(Charsets.UTF_8) }.getOrDefault("(ilegible)"))
            sb.appendLine()
        }

        sb.appendLine("[CRONOLOGÍA DE ACCIONES DEL USUARIO (${eventCount()} eventos)]")
        val timeline = synchronized(lock) { events.toList() }
        if (timeline.isEmpty()) {
            sb.appendLine("  (sin eventos registrados todavía)")
        } else {
            timeline.forEach { sb.appendLine("  $it") }
        }
        sb.appendLine()

        sb.appendLine("[REGISTRO DE ERRORES DE REPRODUCCIÓN (PlaybackErrorLog)]")
        val pbErrors = runCatching { PlaybackErrorLog.read(app) }.getOrDefault(emptyList())
        if (pbErrors.isEmpty()) {
            sb.appendLine("  (sin errores recientes)")
        } else {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
            pbErrors.forEach { e ->
                val whenStr = fmt.format(Date(e.atMs))
                val kind = e.kind.name
                val mode = if (e.live) "LIVE" else "VOD"
                val reason = e.reason?.name ?: e.legacyReason.orEmpty()
                sb.appendLine("  $whenStr [$kind] engine=${e.engine} $mode reason=$reason spec=${e.spec.orEmpty()}")
                e.raw?.takeIf { it.isNotBlank() }?.let { rawLine ->
                    sb.appendLine("    raw=${sanitize(rawLine)}")
                }
            }
        }
        sb.appendLine()

        sb.appendLine("[DIAGNÓSTICO INTERNO DEL REPRODUCTOR]")
        val inMemoryDiag = runCatching {
            LiveDiagnosticsLog.snapshot()
                .lineSequence()
                .filter { it.isNotBlank() }
                .toList()
                .takeLast(400)
        }.getOrDefault(emptyList())
        if (inMemoryDiag.isNotEmpty()) {
            inMemoryDiag.forEach { sb.appendLine("  ${sanitize(it)}") }
        } else {
            val diagFile = listOf(
                File(File(app.filesDir, "diagnostics"), "live_diagnostics.log"),
                File(app.filesDir, "live_diagnostics.log"),
                File(app.filesDir, "diagnostics.log"),
            ).firstOrNull { it.exists() && it.length() > 0L }
            if (diagFile != null) {
                val lines = runCatching { diagFile.readLines(Charsets.UTF_8).takeLast(400) }.getOrDefault(emptyList())
                lines.forEach { sb.appendLine("  ${sanitize(it)}") }
            } else {
                sb.appendLine("  (sin trazas registradas todavía)")
            }
        }
        sb.appendLine("========================================================")
        return sb.toString()
    }
}

private class LocalReportHttpServer(private val context: Context) {
    @Volatile private var running = false
    private var socket: ServerSocket? = null
    private var thread: Thread? = null

    fun start(): String? {
        val ip = findLanIpv4() ?: return null
        val srv = runCatching { ServerSocket(8787) }.getOrNull()
            ?: runCatching { ServerSocket(0) }.getOrNull()
            ?: return null
        socket = srv
        running = true
        val port = srv.localPort
        thread = Thread({
            while (running) {
                val client = runCatching { srv.accept() }.getOrNull() ?: break
                handleClient(client)
            }
        }, "owntv-qr-report").apply { isDaemon = true; start() }
        return "http://$ip:$port/reporte"
    }

    fun stop() {
        running = false
        runCatching { socket?.close() }
        socket = null
        thread = null
    }

    private fun handleClient(client: Socket) {
        runCatching {
            client.use { s ->
                s.soTimeout = 4_000
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val reqLine = reader.readLine().orEmpty()
                while (true) {
                    val h = reader.readLine() ?: break
                    if (h.isEmpty()) break
                }
                val reportBytes = UserActionTracker.buildFullReport(context).toByteArray(Charsets.UTF_8)
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                val isDownload = !reqLine.contains("ver=1")
                val headers = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: text/plain; charset=utf-8\r\n")
                    if (isDownload) {
                        append("Content-Disposition: attachment; filename=\"d_one_reporte_$stamp.txt\"\r\n")
                    }
                    append("Content-Length: ${reportBytes.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }.toByteArray(Charsets.US_ASCII)
                val out = s.getOutputStream()
                out.write(headers)
                out.write(reportBytes)
                out.flush()
            }
        }
    }

    private fun findLanIpv4(): String? = runCatching {
        val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { iface ->
                val n = iface.name.lowercase(Locale.ROOT)
                when {
                    n.startsWith("eth") -> 0
                    n.startsWith("wlan") -> 1
                    else -> 2
                }
            }
        val candidates = ArrayList<String>()
        for (iface in ifaces) {
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val host = addr.hostAddress ?: continue
                    if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
                        return host
                    }
                    candidates.add(host)
                }
            }
        }
        candidates.firstOrNull()
    }.getOrNull()
}

@Composable
fun QrDiagnosticDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var url by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var clearedNotice by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val srv = LocalReportHttpServer(context)
        url = srv.start()
        onDispose { srv.stop() }
    }

    val recent = remember(refreshTick) { UserActionTracker.recentPreview(6) }
    val totalEvents = remember(refreshTick) { UserActionTracker.eventCount() }

    StagePopup(
        onDismiss = onDismiss,
        title = "Descargar reporte local",
        body = "Escribí esta dirección en el navegador de tu PC o celular (misma red Wi-Fi o Ethernet) para descargar el archivo .txt directo. Guardado fuera de la caché.",
        width = 820.mpx,
        buttons = {
            StageButton(
                text = "Limpiar registro",
                icon = DOneIcon.TRASH,
                onClick = {
                    UserActionTracker.clear()
                    clearedNotice = true
                    refreshTick++
                },
                height = 54.mpx,
                textSize = 18,
            )
            StageButton(
                text = "Cerrar",
                onClick = onDismiss,
                tinted = true,
                height = 54.mpx,
                textSize = 18,
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.mpx),
            horizontalArrangement = Arrangement.spacedBy(16.mpx),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.mpx)) {
                Text(
                    url ?: "Conectá el TV por cable Ethernet o Wi-Fi para generar el enlace local",
                    style = stageText(22, 800),
                    color = stageAccent.accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (clearedNotice) "Registro limpiado correctamente." else "Eventos en disco: $totalEvents (tope automático 450, fuera de caché)",
                    style = stageText(15, 500),
                    color = StageColors.Muted,
                )
                Spacer(Modifier.height(4.mpx))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.mpx))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(10.mpx),
                    verticalArrangement = Arrangement.spacedBy(3.mpx),
                ) {
                    if (recent.isEmpty()) {
                        Text("Sin eventos recientes.", style = stageText(13, 400), color = StageColors.Dim)
                    } else {
                        recent.forEach { line ->
                            Text(
                                line,
                                style = stageText(13, 400),
                                color = StageColors.Body,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private object MiniQrEncoder {
    private val DATA_CAP_L = intArrayOf(0, 19, 34, 55, 80, 108)
    private val EC_LEN_L = intArrayOf(0, 7, 10, 15, 20, 26)
    private val ALIGN_POS = arrayOf(
        intArrayOf(),
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
    )

    fun encodeToBitmap(text: String, pixelSize: Int): Bitmap? {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val version = (1..5).firstOrNull { bytes.size + 2 <= DATA_CAP_L[it] } ?: return null
        val size = version * 4 + 17
        val dataCap = DATA_CAP_L[version]
        val ecLen = EC_LEN_L[version]

        val bits = ArrayList<Boolean>(dataCap * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add(((value ushr i) and 1) != 0)
        }
        pushBits(0b0100, 4)
        pushBits(bytes.size, 8)
        bytes.forEach { pushBits(it.toInt() and 0xFF, 8) }
        repeat(minOf(4, dataCap * 8 - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        val dataBytes = ByteArray(dataCap)
        for (i in 0 until bits.size / 8) {
            var b = 0
            for (j in 0 until 8) if (bits[i * 8 + j]) b = b or (1 shl (7 - j))
            dataBytes[i] = b.toByte()
        }
        var padIdx = bits.size / 8
        var padToggle = true
        while (padIdx < dataCap) {
            dataBytes[padIdx++] = (if (padToggle) 0xEC else 0x11).toByte()
            padToggle = !padToggle
        }

        val ecBytes = rsRemainder(dataBytes, ecLen)
        val allCodewords = ByteArray(dataCap + ecLen)
        System.arraycopy(dataBytes, 0, allCodewords, 0, dataCap)
        System.arraycopy(ecBytes, 0, allCodewords, dataCap, ecLen)

        val modules = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }
        fun setFunc(x: Int, y: Int, black: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                modules[y][x] = black
                isFunc[y][x] = true
            }
        }
        fun drawFinder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFunc(cx + dx, cy + dy, dist != 2 && dist != 4)
            }
        }
        drawFinder(3, 3)
        drawFinder(size - 4, 3)
        drawFinder(3, size - 4)
        for (i in 0 until size) {
            if (!isFunc[6][i]) setFunc(i, 6, i % 2 == 0)
            if (!isFunc[i][6]) setFunc(6, i, i % 2 == 0)
        }
        val align = ALIGN_POS[version]
        for (ay in align) for (ax in align) {
            if (isFunc[ay][ax]) continue
            for (dy in -2..2) for (dx in -2..2) {
                setFunc(ax + dx, ay + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
            }
        }
        for (i in 0..8) {
            if (!isFunc[8][i]) setFunc(i, 8, false)
            if (!isFunc[i][8]) setFunc(8, i, false)
        }
        for (i in 0..7) {
            setFunc(size - 1 - i, 8, false)
            setFunc(8, size - 1 - i, false)
        }
        setFunc(8, size - 8, true)

        var bitIndex = 0
        val totalBits = allCodewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                val upward = ((right + 1) and 2) == 0
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunc[y][x]) {
                        val bit = if (bitIndex < totalBits) {
                            ((allCodewords[bitIndex ushr 3].toInt() ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else false
                        val mask = (x + y) % 2 == 0
                        modules[y][x] = bit xor mask
                        bitIndex++
                    }
                }
            }
            right -= 2
        }

        val fmt = 0x77C4
        for (i in 0..5) setFunc(8, i, ((fmt ushr i) and 1) != 0)
        setFunc(8, 7, ((fmt ushr 6) and 1) != 0)
        setFunc(8, 8, ((fmt ushr 7) and 1) != 0)
        setFunc(7, 8, ((fmt ushr 8) and 1) != 0)
        for (i in 9..14) setFunc(14 - i, 8, ((fmt ushr i) and 1) != 0)
        for (i in 0..7) setFunc(size - 1 - i, 8, ((fmt ushr i) and 1) != 0)
        for (i in 8..14) setFunc(8, size - 15 + i, ((fmt ushr i) and 1) != 0)

        val quiet = 2
        val grid = size + quiet * 2
        val scale = (pixelSize / grid).coerceAtLeast(4)
        val dim = grid * scale
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(dim * dim) { android.graphics.Color.WHITE }
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (modules[y][x]) {
                    val py0 = (y + quiet) * scale
                    val px0 = (x + quiet) * scale
                    for (dy in 0 until scale) {
                        val rowOff = (py0 + dy) * dim + px0
                        for (dx in 0 until scale) pixels[rowOff + dx] = android.graphics.Color.BLACK
                    }
                }
            }
        }
        bmp.setPixels(pixels, 0, dim, 0, 0, dim, dim)
        return bmp
    }

    private fun gfMul(a: Int, b: Int): Int {
        var res = 0
        var aa = a
        var bb = b
        repeat(8) {
            if ((bb and 1) != 0) res = res xor aa
            val hi = (aa and 0x80) != 0
            aa = (aa shl 1) and 0xFF
            if (hi) aa = aa xor 0x1D
            bb = bb ushr 1
        }
        return res
    }

    private fun rsRemainder(data: ByteArray, degree: Int): ByteArray {
        val gen = IntArray(degree)
        gen[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                gen[j] = gfMul(gen[j], root)
                if (j + 1 < degree) gen[j] = gen[j] xor gen[j + 1]
            }
            root = gfMul(root, 2)
        }
        val rem = IntArray(degree)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, degree - 1)
            rem[degree - 1] = 0
            for (j in 0 until degree) rem[j] = rem[j] xor gfMul(gen[j], factor)
        }
        return ByteArray(degree) { rem[it].toByte() }
    }
}
