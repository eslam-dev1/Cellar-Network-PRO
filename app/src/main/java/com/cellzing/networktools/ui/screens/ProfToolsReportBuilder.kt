package com.cellzing.networktools.ui.screens

import com.cellzing.networktools.ui.i18n.AppStrings
import com.cellzing.networktools.util.DateTimeFormatters
import org.json.JSONArray
import org.json.JSONObject

internal data class ProfToolsReportPayload(
    val profileLabel: String,
    val lockedPci: Int?,
    val rsrpDbm: Int,
    val rsrqDb: Float,
    val sinrDb: Float,
    val rssiDbm: Int,
    val carrierName: String,
    val activeCell: SimNeighborCell,
    val handoverCount: Int,
    val nrFallbacks: Int,
    val bufferbloatGrade: String,
    val bufferbloatIdlePingMs: Float,
    val bufferbloatLoadedPingMs: Float,
    val recentEvents: List<RfEventLogEntry>
)

internal object ProfToolsReportBuilder {

    fun buildTextReport(
        payload: ProfToolsReportPayload,
        s: AppStrings,
        nowMillis: Long = System.currentTimeMillis()
    ): String = buildString {
        appendLine("=== ${s.profToolsTitle} ===")
        appendLine(DateTimeFormatters.formatIsoDateTime(nowMillis))
        appendLine("${s.profToolsRfProfileTitle}: ${payload.profileLabel}")
        appendLine("${s.profToolsNeighborLockTitle}: ${if (payload.lockedPci != null) "PCI #${payload.lockedPci}" else s.ptAutoModeBtn}")
        appendLine()
        appendLine("--- ${s.ptLiveRfTitle} ---")
        appendLine(" - RSRP: ${payload.rsrpDbm} dBm")
        appendLine(" - RSRQ: ${payload.rsrqDb} dB")
        appendLine(" - SINR: ${payload.sinrDb} dB")
        appendLine(" - RSSI: ${payload.rssiDbm} dBm")
        appendLine()
        appendLine("--- ${s.ptServingCellHeader} ---")
        appendLine(" - Carrier: ${payload.carrierName.ifBlank { "STC / Telecom" }}")
        appendLine(" - MCC: 420 | MNC: 01")
        appendLine(" - TAC: 41920")
        appendLine(" - PCI: ${payload.activeCell.pci}")
        appendLine(" - Cell ID (ECI/NCI): ${payload.activeCell.cellId}")
        appendLine(" - Tech/Band: ${payload.activeCell.tech} • ${payload.activeCell.band}")
        appendLine(" - ARFCN: ${payload.activeCell.arfcn}")
        appendLine(" - ${s.ptApproxDistanceLabel}: ~${payload.activeCell.approxDistanceMeters} ${s.metersUnit}")
        appendLine()
        appendLine("--- ${s.ptHandoverTrackerTitle} ---")
        appendLine(" - ${s.ptHandoverCountLabel}: ${payload.handoverCount}")
        appendLine(" - ${s.ptNrFallbackLabel}: ${payload.nrFallbacks}")
        appendLine()
        appendLine("--- ${s.profToolsBufferbloatTitle} ---")
        appendLine(" - ${s.ptGradePrefix} ${payload.bufferbloatGrade}")
        appendLine(" - Idle Ping: ${payload.bufferbloatIdlePingMs} ms")
        appendLine(" - Loaded Ping: ${payload.bufferbloatLoadedPingMs} ms")
        appendLine()
        appendLine("--- ${s.profToolsEventLogTitle} ---")
        payload.recentEvents.take(10).forEach { log ->
            appendLine(" [${DateTimeFormatters.formatTimeWithSeconds(log.timestampMillis)}] ${log.title}: ${log.detail}")
        }
    }

    fun buildJsonReport(
        payload: ProfToolsReportPayload,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val eventsArray = JSONArray().apply {
            payload.recentEvents.take(10).forEach { event ->
                put(
                    JSONObject().apply {
                        put("timestamp", DateTimeFormatters.formatIsoDateTime(event.timestampMillis))
                        put("timestampMillis", event.timestampMillis)
                        put("title", event.title)
                        put("detail", event.detail)
                        put("isAlert", event.isAlert)
                    }
                )
            }
        }

        val root = JSONObject().apply {
            put("generatedAt", DateTimeFormatters.formatIsoDateTime(nowMillis))
            put("generatedAtMillis", nowMillis)
            put("profile", payload.profileLabel)
            put("neighborLockPci", payload.lockedPci ?: JSONObject.NULL)
            put(
                "liveRf",
                JSONObject().apply {
                    put("rsrpDbm", payload.rsrpDbm)
                    put("rsrqDb", payload.rsrqDb.toDouble())
                    put("sinrDb", payload.sinrDb.toDouble())
                    put("rssiDbm", payload.rssiDbm)
                }
            )
            put(
                "servingCell",
                JSONObject().apply {
                    put("carrier", payload.carrierName.ifBlank { "STC / Telecom" })
                    put("mcc", 420)
                    put("mnc", 1)
                    put("tac", 41920)
                    put("pci", payload.activeCell.pci)
                    put("cellId", payload.activeCell.cellId)
                    put("technology", payload.activeCell.tech)
                    put("band", payload.activeCell.band)
                    put("arfcn", payload.activeCell.arfcn)
                    put("approxDistanceMeters", payload.activeCell.approxDistanceMeters)
                }
            )
            put(
                "handovers",
                JSONObject().apply {
                    put("handoverCount", payload.handoverCount)
                    put("nrFallbackCount", payload.nrFallbacks)
                }
            )
            put(
                "bufferbloat",
                JSONObject().apply {
                    put("grade", payload.bufferbloatGrade)
                    put("idlePingMs", payload.bufferbloatIdlePingMs.toDouble())
                    put("loadedPingMs", payload.bufferbloatLoadedPingMs.toDouble())
                }
            )
            put("recentEvents", eventsArray)
        }
        return root.toString(2)
    }
}
