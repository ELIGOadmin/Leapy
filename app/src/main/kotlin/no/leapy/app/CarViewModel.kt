package no.leapy.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import no.leapy.core.CarStatus
import no.leapy.core.Command
import no.leapy.core.CommandLog
import no.leapy.core.LeapmotorClient
import no.leapy.core.LeapmotorTimeoutException
import no.leapy.core.LeapmotorException
import no.leapy.core.ShareInvitation
import no.leapy.core.Vehicle
import no.leapy.core.obj
import no.leapy.core.parseJson

data class UiState(
    val loggedIn: Boolean = false,
    val loggingIn: Boolean = false,
    val refreshing: Boolean = false,
    val vehicles: List<Vehicle> = emptyList(),
    val vehicle: Vehicle? = null,
    val status: CarStatus? = null,
    val lastFetchMillis: Long? = null,
    val invitations: List<ShareInvitation> = emptyList(),
    /** Labels of the commands on their way to the car: their icons are blue. Other controls stay usable. */
    val sending: Set<String> = emptySet(),
    /** Labels of the commands the car just confirmed: their icons are green for a few seconds. */
    val confirmed: Set<String> = emptySet(),
    /** Labels of the commands that just failed: their icons are red for a few seconds. */
    val failed: Set<String> = emptySet(),
    val message: String? = null,
    val error: String? = null,
    val climateTemp: Int = 21,
    val hasPin: Boolean = false,
    val carImage: CarImagePackage? = null,
    /** Paint colour the car picture is shown in; null shows Leapmotor's picture as it is. */
    val carColor: PaintColor? = null,
    /** The quick actions on the home screen, in order. Kept across logins. */
    val quickItems: List<String> = emptyList(),
    /** True while the app asks the car itself to send fresh status. */
    val waking: Boolean = false,
) {
    /** Some command on its way to the car, or null when none is. */
    val busy: String? get() = sending.firstOrNull()
}

class CarViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)
    private var client: LeapmotorClient? = null

    private val uiPrefs = app.getSharedPreferences("leapy_ui", android.content.Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        UiState(climateTemp = store.lastClimateTemp, carColor = PaintColor.of(uiPrefs.getString("car_color", null)), quickItems = uiPrefs.getString("quick", null)?.split(',')?.filter { it.isNotBlank() } ?: emptyList()),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        store.credentials?.let { c ->
            client = newClient(c)
            val cached = store.lastStatusJson?.let { runCatching { CarStatus.parse(parseJson(it).obj!!) }.getOrNull() }
            _state.update { it.copy(loggedIn = true, status = cached, hasPin = c.pin.isNotBlank()) }
            refresh()
        }
    }

    private fun newClient(c: Credentials) =
        LeapmotorClient(c.email, c.password, c.pin, store.session, onSessionChanged = { store.session = it })

    fun login(email: String, password: String, pin: String) {
        val c = Credentials(email.trim(), password, pin.trim())
        _state.update { it.copy(loggingIn = true, error = null) }
        viewModelScope.launch {
            try {
                val cl = LeapmotorClient(c.email, c.password, c.pin, null, onSessionChanged = { store.session = it })
                withContext(Dispatchers.IO) { cl.login() }
                store.credentials = c
                client = cl
                _state.update { it.copy(loggedIn = true, loggingIn = false, hasPin = c.pin.isNotBlank()) }
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(loggingIn = false, error = friendly(e)) }
            }
        }
    }

    fun logout() {
        DoorAlerts.stop(getApplication())
        store.clear()
        java.io.File(getApplication<Application>().filesDir, "car").deleteRecursively()
        client = null
        _state.value = UiState(quickItems = _state.value.quickItems)
    }

    fun updatePin(pin: String) {
        val c = store.credentials ?: return
        val n = c.copy(pin = pin.trim())
        store.credentials = n
        client = newClient(n)
        _state.update { it.copy(hasPin = n.pin.isNotBlank(), message = "PIN-koden er lagret") }
    }

    fun selectVehicle(v: Vehicle) {
        store.selectedVin = v.vin
        _state.update { it.copy(vehicle = v, status = null, carImage = null) }
        refresh()
    }

    fun refresh(silent: Boolean = false) {
        val cl = client ?: return
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = !silent, error = if (silent) it.error else null) }
        viewModelScope.launch {
            try {
                val vehicles = withContext(Dispatchers.IO) { cl.vehicles(forceRefresh = _state.value.vehicles.isEmpty()) }
                if (vehicles.isEmpty()) {
                    val inv = withContext(Dispatchers.IO) { cl.shareInvitations() }
                    _state.update { it.copy(refreshing = false, vehicles = emptyList(), vehicle = null, invitations = inv) }
                    return@launch
                }
                val v = vehicles.firstOrNull { it.vin == store.selectedVin } ?: vehicles.first()
                val raw: JsonObject = withContext(Dispatchers.IO) { cl.rawStatus(v) }
                if (_state.value.carImage == null) loadCarImage(cl, v)
                store.lastStatusJson = raw.toString()
                logVehicle(v)
                logShade(raw)
                DoorAlerts.observe(getApplication(), CarStatus.parse(raw))
                _state.update {
                    it.copy(
                        refreshing = false, vehicles = vehicles, vehicle = v, invitations = emptyList(),
                        status = withExpected(CarStatus.parse(raw)), lastFetchMillis = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(refreshing = false, error = if (silent) it.error else friendly(e)) }
            }
        }
    }

    private var carImageLoading = false

    /** Loads Leapmotor's picture of this car, cached on the phone after the first download. */
    private fun loadCarImage(cl: LeapmotorClient, v: Vehicle) {
        if (carImageLoading) return
        carImageLoading = true
        viewModelScope.launch {
            try {
                val pkg = withContext(Dispatchers.IO) {
                    val dir = java.io.File(getApplication<Application>().filesDir, "car").apply { mkdirs() }
                    val cached = dir.listFiles()?.firstOrNull { it.name.startsWith(v.vin) }
                    val bytes = cached?.readBytes() ?: run {
                        val key = cl.carPictureKey(v) ?: return@withContext null
                        cl.carPicturePackage(key).also { java.io.File(dir, "${v.vin}.zip").writeBytes(it) }
                    }
                    CarImagePackage.fromZip(bytes)?.also { it.paint }
                }
                if (pkg != null) _state.update { it.copy(carImage = pkg) }
            } catch (_: Exception) {
                // No picture: the home screen simply shows none.
            } finally {
                carImageLoading = false
            }
        }
    }

    fun acceptInvitation(inv: ShareInvitation) {
        val cl = client ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { cl.acceptShare(inv) }
                _state.update { it.copy(message = "Bilen er lagt til", vehicles = emptyList()) }
                delay(1500)
                refresh()
            } catch (e: Exception) {
                _state.update { it.copy(error = friendly(e)) }
            }
        }
    }

    private fun logTap(cmd: Command): CarViewModel {
        if (cmd.cmdId == "240" || cmd.cmdId == "300") {
            val st = _state.value
            CommandLog.add("Trykk: ${cmd.label}${if (cmd.label in st.sending) " (venter fortsatt på forrige, ignorert)" else ""}")
        }
        return this
    }

    fun send(cmd: Command) = logTap(cmd).run(cmd.label, expectedAfter(cmd), Command.sunshadeTarget(cmd), expectKey(cmd)) { cl, vin -> cl.send(vin, cmd) }

    /** Commands with the same key change the same thing, so a newer one replaces the older expected state. */
    private fun expectKey(cmd: Command): String =
        if (cmd.cmdId == "301") "301:" + cmd.content.substringAfter("\"").substringBefore(",") else cmd.cmdId

    fun startClimate(mode: Command.Companion.ClimateMode, temp: Int, fan: Int) {
        store.lastClimateTemp = temp
        _state.update { it.copy(climateTemp = temp) }
        send(Command.climate("Klima ${temp}°", mode, temp, fan))
    }

    fun setChargeLimit(percent: Int) = run("Ladegrense $percent %") { cl, vin -> cl.setChargeLimit(vin, percent) }

    /**
     * What the status should look like after a command the car accepted. Leapmotor's cloud often
     * keeps reporting the old value for a while, so the app shows the expected state until the car
     * reports the same thing (or a few minutes pass).
     */
    private class Expected(val patch: (CarStatus) -> CarStatus, val until: Long, val key: String? = null)
    private val expected = mutableListOf<Expected>()

    private fun withExpected(s: CarStatus): CarStatus = synchronized(expected) {
        val now = System.currentTimeMillis()
        expected.removeAll { it.until < now || it.patch(s) == s }
        expected.fold(s) { acc, e -> e.patch(acc) }
    }

    private fun expectedAfter(cmd: Command): ((CarStatus) -> CarStatus)? = when {
        cmd == Command.LOCK -> { s: CarStatus -> s.copy(locked = true) }
        cmd == Command.UNLOCK -> { s: CarStatus -> s.copy(locked = false) }
        cmd == Command.TRUNK_OPEN -> { s: CarStatus -> s.copy(tailgateOpen = true) }
        cmd == Command.TRUNK_CLOSE -> { s: CarStatus -> s.copy(tailgateOpen = false) }
        cmd == Command.SENTRY_ON -> { s: CarStatus -> s.copy(sentryMode = true) }
        cmd == Command.SENTRY_OFF -> { s: CarStatus -> s.copy(sentryMode = false) }
        cmd == Command.STEERING_HEAT_ON -> { s: CarStatus -> s.copy(steeringWheelHeat = true) }
        cmd == Command.STEERING_HEAT_OFF -> { s: CarStatus -> s.copy(steeringWheelHeat = false) }
        cmd == Command.MIRROR_HEAT_ON -> { s: CarStatus -> s.copy(mirrorHeatOn = true) }
        cmd == Command.MIRROR_HEAT_OFF -> { s: CarStatus -> s.copy(mirrorHeatOn = false) }
        cmd == Command.DEFROST -> { s: CarStatus -> s.copy(defrostOn = true, acOn = true) }
        cmd == Command.QUICK_HEAT -> { s: CarStatus -> s.copy(rapidHeatOn = true, acOn = true) }
        cmd == Command.QUICK_COOL -> { s: CarStatus -> s.copy(acOn = true) }
        cmd == Command.AC_OFF -> { s: CarStatus -> s.copy(acOn = false, defrostOn = false, rapidHeatOn = false) }
        cmd.cmdId == "170" -> { s: CarStatus -> s.copy(acOn = true) }
        cmd.cmdId == "301" -> {
            // Content is {"value":"<position>,<level>"}: 1 = driver, 2 = passenger.
            val v = Regex("\"(\\d+),(\\d+)\"").find(cmd.content)?.groupValues
            val pos = v?.get(1)?.toIntOrNull(); val level = v?.get(2)?.toIntOrNull()
            when {
                level == null -> null
                pos == 1 -> { s: CarStatus -> s.copy(driverSeatHeat = level) }
                pos == 2 -> { s: CarStatus -> s.copy(passengerSeatHeat = level) }
                else -> null
            }
        }
        else -> null
    }

    private fun run(label: String, expect: ((CarStatus) -> CarStatus)? = null, sunshadeTarget: Int? = null, key: String? = null, action: (LeapmotorClient, String) -> Unit) {
        val cl = client ?: return
        val vin = _state.value.vehicle?.vin ?: return
        // Only the same command is ignored while it runs; every other control stays usable.
        if (label in _state.value.sending) return
        feedbackJobs.remove(label)?.cancel()
        _state.update { it.copy(sending = it.sending + label, confirmed = it.confirmed - label, failed = it.failed - label, error = null, message = null) }
        val startShade = _state.value.status?.sunshadeLevel
        viewModelScope.launch {
            try {
                try {
                    withContext(Dispatchers.IO) { action(cl, vin) }
                } catch (e: LeapmotorTimeoutException) {
                    // The sunshade often moves without the car ever confirming the command in time.
                    // Judge by what the car reports instead of by the missing answer.
                    if (sunshadeTarget == null || !shadeMoved(cl, startShade, sunshadeTarget)) throw if (sunshadeTarget == null) e
                        else LeapmotorException("Solskjermen flyttet seg ikke. Bilen svarte ikke på kommandoen (svar ${e.lastResult}).")
                }
                // The car accepted it: show the new state right away.
                if (expect != null) {
                    synchronized(expected) {
                        // E.g. seat heat 3 then off: the old "level 3" must not come back once the car reports off.
                        if (key != null) expected.removeAll { it.key == key }
                        expected += Expected(expect, System.currentTimeMillis() + 5 * 60_000, key)
                    }
                    _state.update { st -> st.copy(status = st.status?.let(expect)) }
                }
                hotUntil = System.currentTimeMillis() + 3 * 60_000
                // The car answered: the icon turns green (the sunshade only once it has moved).
                if (sunshadeTarget == null) done(label)
                delay(3000)
                runCatching { fetchStatus(cl) }
                if (sunshadeTarget != null) {
                    for (i in 0 until 10) {
                        val level = _state.value.status?.sunshadeLevel
                        if (level != null && kotlin.math.abs(level - sunshadeTarget) <= 1 && (level == 0) == (sunshadeTarget == 0)) break
                        delay(2500)
                        runCatching { fetchStatus(cl) }
                    }
                    done(label)
                }
            } catch (e: Exception) {
                _state.update { it.copy(sending = it.sending - label, confirmed = it.confirmed - label, failed = it.failed + label, error = friendly(e)) }
                fadeFeedback(label)
            }
        }
    }

    /** Polls status for up to ~40 s and says whether the sunshade left [start] or reached [target]. */
    private suspend fun shadeMoved(cl: LeapmotorClient, start: Int?, target: Int): Boolean {
        for (i in 0 until 16) {
            runCatching { fetchStatus(cl) }
            val level = _state.value.status?.sunshadeLevel
            // Only a real change counts. "Already at the target" says nothing, since the C10 reports
            // only open/closed and that report can be stale.
            if (level != null && if (start != null) level != start else level == target) return true
            delay(2500)
        }
        return false
    }

    private fun done(label: String) {
        _state.update { it.copy(sending = it.sending - label, confirmed = it.confirmed + label) }
        fadeFeedback(label)
    }

    private val feedbackJobs = mutableMapOf<String, kotlinx.coroutines.Job>()

    /** Green (or red) stays a moment after the command is done, then the icon goes back to normal. */
    private fun fadeFeedback(label: String) {
        feedbackJobs.remove(label)?.cancel()
        feedbackJobs[label] = viewModelScope.launch {
            delay(2500)
            _state.update { it.copy(confirmed = it.confirmed - label, failed = it.failed - label) }
            feedbackJobs.remove(label)
        }
    }

    // ------------------------------------------------------------------ live status

    private var liveJob: Job? = null
    /** Poll often until this time: right after a wake-up or a command. */
    private var hotUntil = 0L
    private var lastAutoWake = 0L

    /** How old the car's own data is, or null when the car gives no time stamp. */
    private fun dataAgeMillis(): Long? = _state.value.status?.collectedAtMillis?.let { System.currentTimeMillis() - it }

    /**
     * Keeps the status fresh while the app is on screen. Leapmotor's cloud only holds what the car
     * last sent, so when that is old (the car is asleep) the app wakes the car once, then polls.
     */
    fun startLive() {
        if (liveJob?.isActive == true) return
        liveJob = viewModelScope.launch {
            refresh(silent = true)
            delay(500)
            while (_state.value.refreshing) delay(250)
            if ((dataAgeMillis() ?: 0) > STALE_MS && System.currentTimeMillis() - lastAutoWake > STALE_MS) {
                lastAutoWake = System.currentTimeMillis()
                wakeCar(auto = true)
            }
            while (true) {
                val hot = _state.value.status?.isCharging == true || System.currentTimeMillis() < hotUntil
                delay(if (hot) 10_000 else 30_000)
                if (_state.value.waking || _state.value.busy != null) continue
                // Still old after a while with the app open: the car went back to sleep, wake it again.
                if ((dataAgeMillis() ?: 0) > STALE_MS && System.currentTimeMillis() - lastAutoWake > STALE_MS) {
                    lastAutoWake = System.currentTimeMillis()
                    wakeCar(auto = true)
                } else {
                    refresh(silent = true)
                }
            }
        }
    }

    /**
     * Pull down from the top: fetch the cloud's status, and when the car's own data is more than a
     * minute old, also ask the car itself to report in.
     */
    fun pullRefresh() {
        val age = dataAgeMillis()
        if (age != null && age > 60_000 && _state.value.hasPin && _state.value.status?.mirrorHeatOn != true) wakeCar()
        else refresh()
    }

    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
    }

    /**
     * Asks the car to report in. There is no "send status" call in Leapmotor's API, so this sends a
     * harmless command (mirror heat off) that wakes the car's modem; the car then uploads fresh status.
     */
    fun wakeCar(auto: Boolean = false) {
        val cl = client ?: return
        val vin = _state.value.vehicle?.vin ?: return
        val st = _state.value
        if (st.waking || st.busy != null) return
        if (!st.hasPin) {
            if (!auto) _state.update { it.copy(message = "Legg inn PIN-koden under Innstillinger for å kunne vekke bilen") }
            else refresh(silent = true)
            return
        }
        // Mirror heat is on: the car is awake, and switching it off would change something.
        if (st.status?.mirrorHeatOn == true) { refresh(); return }
        val before = st.status?.collectedAtMillis ?: 0L
        _state.update { it.copy(waking = true) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { cl.send(vin, Command.WAKE) }
                hotUntil = System.currentTimeMillis() + 3 * 60_000
                for (i in 0 until 12) {
                    delay(if (i == 0) 2000 else 4000)
                    runCatching { fetchStatus(cl) }
                    val c = _state.value.status?.collectedAtMillis ?: continue
                    if (c > before && System.currentTimeMillis() - c < STALE_MS) break
                }
                _state.update { it.copy(waking = false) }
            } catch (e: Exception) {
                _state.update { it.copy(waking = false, error = if (auto) it.error else friendly(e)) }
            }
        }
    }

    fun setCarColor(color: PaintColor?) {
        uiPrefs.edit().putString("car_color", color?.name).apply()
        _state.update { it.copy(carColor = color) }
    }

    fun setQuickItems(items: List<String>) {
        uiPrefs.edit().putString("quick", items.joinToString(",")).apply()
        _state.update { it.copy(quickItems = items) }
    }

    private suspend fun fetchStatus(cl: LeapmotorClient) {
        val v = _state.value.vehicle ?: return
        val raw: JsonObject = withContext(Dispatchers.IO) { cl.rawStatus(v) }
        store.lastStatusJson = raw.toString()
        logShade(raw)
        DoorAlerts.observe(getApplication(), CarStatus.parse(raw))
        _state.update { it.copy(status = withExpected(CarStatus.parse(raw)), lastFetchMillis = System.currentTimeMillis()) }
    }

    private var loggedVin: String? = null
    private var lastShadeRaw: String? = null

    /** Writes the car's model and its remote-control rights (rightList) to the command log once. */
    private fun logVehicle(v: Vehicle) {
        if (loggedVin == v.vin) return
        loggedVin = v.vin
        CommandLog.add("Bil: ${v.carType}${if (v.isShared) " (delt)" else ""}, rettigheter: ${v.rights.sorted().joinToString(",").ifEmpty { "ingen" }}")
    }

    /** Logs what the car reports for the sunshade whenever it changes. */
    private fun logShade(raw: JsonObject) {
        val sig = raw["signal"].obj
        val now = "sunShade=${raw["sunShade"]} signal1724=${sig?.get("1724")} (tid ${sig?.get("sts") ?: raw["collectTime"]})"
        val key = now.substringBefore(" (tid")
        if (key != lastShadeRaw) { lastShadeRaw = key; CommandLog.add("Solskjerm-status: $now") }
    }

    fun commandLog(): String = CommandLog.text()

    fun clearMessages() = _state.update { it.copy(message = null, error = null) }

    companion object {
        /** Car data older than this counts as old: the car is probably asleep. */
        const val STALE_MS = 10 * 60_000L
    }

    private fun friendly(e: Exception): String = when {
        e.message.isNullOrBlank() -> "Noe gikk galt (${e.javaClass.simpleName})"
        else -> e.message!!
    }
}
