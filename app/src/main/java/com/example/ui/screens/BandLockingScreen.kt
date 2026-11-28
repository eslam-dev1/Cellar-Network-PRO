package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.ui.NetworkUiState
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.TabularMonoStyle

enum class BandTier(val label: String) {
    ALL("جميع النطاقات"),
    LOW("منخفض (مدى واختراق)"),
    MID("متوسط (توازن)"),
    HIGH("عالي / 5G (سرعة)")
}

data class FrequencyBandSpec(
    val id: String,
    val title: String,
    val frequencyMhz: String,
    val technology: String,
    val tier: BandTier,
    val arfcnRange: String,
    val rangeScore: Float,
    val speedScore: Float,
    val bestFor: String,
    val pros: List<String>,
    val cons: List<String>
)

private object FrequencyBandCatalog {
    val allBands = listOf(
        FrequencyBandSpec(
            id = "B28",
            title = "Band 28 (APT)",
            frequencyMhz = "700 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 9210–9659",
            rangeScore = 0.96f,
            speedScore = 0.42f,
            bestFor = "المناطق الريفية والأدوار السفلية",
            pros = listOf(
                "أقوى اختراق للجدران الخرسانية والأقبية",
                "تغطية واسعة جداً لمسافات طويلة بعيداً عن البرج",
                "استهلاك طاقة أقل للمودم أثناء التنقل"
            ),
            cons = listOf(
                "عرض نطاق محدود نسبياً (غالباً 10–15 MHz)",
                "سرعة تنزيل أقل عند ازدحام المستخدمين في نفس البرج"
            )
        ),
        FrequencyBandSpec(
            id = "B20",
            title = "Band 20 (DD)",
            frequencyMhz = "800 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 6150–6449",
            rangeScore = 0.92f,
            speedScore = 0.48f,
            bestFor = "الاستقرار داخل المباني والطرق السريعة",
            pros = listOf(
                "ثبات ممتاز للإشارة داخل المنازل والمكاتب المغلقة",
                "يقلل تقطّع الاتصال والتبديل المتكرر بين الأبراج (Handover)",
                "مناسب للمكالمات الصوتية VoLTE والمراقبة المستمرة"
            ),
            cons = listOf(
                "عرض قناة محدود قد يسبب بطئاً وقت الذروة",
                "كمون (Ping) أعلى قليلاً من النطاقات العالية المزدحمة أقل"
            )
        ),
        FrequencyBandSpec(
            id = "B8",
            title = "Band 8 (E-GSM)",
            frequencyMhz = "900 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.LOW,
            arfcnRange = "EARFCN 3450–3799",
            rangeScore = 0.88f,
            speedScore = 0.40f,
            bestFor = "دعم التغطية في المناطق ذات الإشارة الضعيفة",
            pros = listOf(
                "مدى تغطية واسع واستقرار جيد في المناطق متوسطة الكثافة",
                "جيد كقناة أساسية (PCC) لتثبيت الاتصال وتقليل فقدان الشبكة"
            ),
            cons = listOf(
                "عرض نطاق ضيق جداً (5–10 MHz في أغلب الشبكات)",
                "غير مناسب لتحميل الملفات الكبيرة بسرعة عالية بمفرده"
            )
        ),
        FrequencyBandSpec(
            id = "B3",
            title = "Band 3 (DCS)",
            frequencyMhz = "1800 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.MID,
            arfcnRange = "EARFCN 1200–1949",
            rangeScore = 0.70f,
            speedScore = 0.78f,
            bestFor = "أفضل توازن يومي بين السرعة والثبات",
            pros = listOf(
                "توازن مثالي بين مدى التغطية وسرعة التنزيل والرفع",
                "يتوفر غالباً بعرض نطاق 15–20 MHz مع دعم تجميع الموجات (CA)",
                "كمون منخفض ومناسب للألعاب والبث المباشر"
            ),
            cons = listOf(
                "يضعف داخل الغرف العميقة مقارنة بنطاق 700/800 MHz",
                "قد يزدحم في المراكز التجارية وأوقات الذروة المسائية"
            )
        ),
        FrequencyBandSpec(
            id = "B1",
            title = "Band 1 (IMT)",
            frequencyMhz = "2100 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.MID,
            arfcnRange = "EARFCN 0–599",
            rangeScore = 0.64f,
            speedScore = 0.76f,
            bestFor = "المدن والمناطق الحضرية عالية الكثافة",
            pros = listOf(
                "سعة بيانات عالية وكمون منخفض في المدن",
                "ممتاز عند دمجه مع B3 أو B20 عبر تجميع الموجات (CA)"
            ),
            cons = listOf(
                "اختراق أقل للجدران السميكة مقارنة بالترددات المنخفضة",
                "يتأثر بسرعة عند الابتعاد عن محطة الإرسال"
            )
        ),
        FrequencyBandSpec(
            id = "B40",
            title = "Band 40 (TDD)",
            frequencyMhz = "2300 MHz",
            technology = "4G LTE TDD",
            tier = BandTier.HIGH,
            arfcnRange = "EARFCN 38650–39649",
            rangeScore = 0.50f,
            speedScore = 0.86f,
            bestFor = "سرعات تنزيل عالية في الأماكن المفتوحة",
            pros = listOf(
                "سرعة تنزيل ممتازة بفضل تخصيص فترات TDD الأكبر للتنزيل",
                "ازدحام أقل من النطاقات الافتراضية في بعض المناطق"
            ),
            cons = listOf(
                "سرعة الرفع أقل مقارنة بنطاقات FDD المتماثلة",
                "نطاق تغطية أقصر ويضعف سريعاً خلف العوائق"
            )
        ),
        FrequencyBandSpec(
            id = "B7",
            title = "Band 7 (IMT-E)",
            frequencyMhz = "2600 MHz",
            technology = "4G LTE FDD",
            tier = BandTier.HIGH,
            arfcnRange = "EARFCN 2750–3449",
            rangeScore = 0.44f,
            speedScore = 0.90f,
            bestFor = "أقصى سرعة 4G قرب الأبراج وفي الميادين",
            pros = listOf(
                "أعلى سرعات 4G LTE بفضل عرض القناة الواسع (20 MHz)",
                "ازدحام أقل غالباً من B3/B20 مما يقلل التذبذب قرب البرج"
            ),
            cons = listOf(
                "مدى تغطية قصير وضعف واضح داخل المباني المغلقة",
                "يرفع استهلاك البطارية إذا كانت الإشارة ضعيفة (-108 dBm فأقل)"
            )
        ),
        FrequencyBandSpec(
            id = "n78",
            title = "Band n78 (C-Band)",
            frequencyMhz = "3500 MHz",
            technology = "5G NR TDD",
            tier = BandTier.HIGH,
            arfcnRange = "NR-ARFCN 620000–680000",
            rangeScore = 0.38f,
            speedScore = 0.98f,
            bestFor = "أعلى سرعات 5G وزمن استجابة فائق الانخفاض",
            pros = listOf(
                "سرعات فائقة تصل إلى مئات الميجابت وكمون فائق الانخفاض",
                "سعة ضخمة تتحمل الازدحام الشديد دون هبوط ملحوظ"
            ),
            cons = listOf(
                "أقصر مدى تغطية وأضعف اختراق للجدران والنوافذ العازلة",
                "يستهلك طاقة أكبر للمودم وقد ينقطع عند التحرك السريع"
            )
        )
    )
}

@Composable
fun BandLockingScreen(
    state: NetworkUiState,
    onApplyBandLock: (Set<String>, (String) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetryColors = LocalTelemetryColors.current
    val savedLockedBands = state.preferences.lockedFrequencyBandIds
    val activeServingBandLabel = state.telemetry.fieldTest.servingCell?.bandLabel ?: "--"

    var draftSelectedBands by remember { mutableStateOf(savedLockedBands) }
    LaunchedEffect(savedLockedBands) {
        draftSelectedBands = savedLockedBands
    }

    var selectedFilter by rememberSaveable { mutableStateOf(BandTier.ALL) }
    val visibleBands = remember(selectedFilter) {
        if (selectedFilter == BandTier.ALL) {
            FrequencyBandCatalog.allBands
        } else {
            FrequencyBandCatalog.allBands.filter { it.tier == selectedFilter }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("band_locking_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Serving Band & Lock Summary Header
        item {
            val isLocked = savedLockedBands.isNotEmpty()
            val accent = if (isLocked) MaterialTheme.colorScheme.primary else telemetryColors.excellent
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = accent
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "تثبيت نطاقات التردد (Band Locking)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isLocked) {
                                        "مقفل على: ${savedLockedBands.sorted().joinToString(" + ")}"
                                    } else {
                                        "الوضع التلقائي (المودم يختار أفضل نطاق)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "النطاق النشط حالياً على البرج:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = activeServingBandLabel,
                            style = TabularMonoStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = telemetryColors.good
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حالة قفل الراديو على المودم:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.modemLockStatus.activeLockSummary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2. Quick Stability Presets + Apply / Reset Controls
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ملفات ثبات سريعة (Presets)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = draftSelectedBands.isEmpty(),
                            onClick = { draftSelectedBands = emptySet() },
                            label = { Text("تلقائي (Auto)") },
                            modifier = Modifier.testTag("band_preset_auto")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B28", "B20", "B8"),
                            onClick = { draftSelectedBands = setOf("B28", "B20", "B8") },
                            label = { Text("ثبات داخلي (Low-Band)") },
                            modifier = Modifier.testTag("band_preset_indoor")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B1", "B3", "B20"),
                            onClick = { draftSelectedBands = setOf("B1", "B3", "B20") },
                            label = { Text("توازن يومي (B1+B3+B20)") },
                            modifier = Modifier.testTag("band_preset_balanced")
                        )
                        FilterChip(
                            selected = draftSelectedBands == setOf("B3", "B7", "n78"),
                            onClick = { draftSelectedBands = setOf("B3", "B7", "n78") },
                            label = { Text("سرعة قصوى (High+5G)") },
                            modifier = Modifier.testTag("band_preset_speed")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onApplyBandLock(draftSelectedBands, onShowMessage) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("apply_band_lock_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (draftSelectedBands.isEmpty()) "تطبيق الوضع التلقائي"
                                else "تثبيت (${draftSelectedBands.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                draftSelectedBands = emptySet()
                                onApplyBandLock(emptySet(), onShowMessage)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reset_band_lock_button")
                        ) {
                            Text("إلغاء القفل")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            when (val outcome = NetworkControlActions.openRadioInfoMenu(context)) {
                                is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
                                is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("band_lock_open_radio_info_button")
                    ) {
                        Icon(Icons.Rounded.SettingsInputAntenna, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فتح قائمة الراديو الهندسية بالنظام (*#*#4636#*#*)")
                    }
                }
            }
        }

        // 3. Tier Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BandTier.entries.forEach { tier ->
                    FilterChip(
                        selected = selectedFilter == tier,
                        onClick = { selectedFilter = tier },
                        label = { Text(tier.label, fontSize = 12.sp) },
                        modifier = Modifier.testTag("band_filter_${tier.name}")
                    )
                }
            }
        }

        // 4. Individual Frequency Band Cards with Pros & Cons Breakdown
        items(visibleBands, key = { it.id }) { band ->
            val isSelected = band.id in draftSelectedBands
            val isLiveServing = activeServingBandLabel.contains(band.id, ignoreCase = true) ||
                activeServingBandLabel.contains(band.frequencyMhz.substringBefore(" "), ignoreCase = true)

            FrequencyBandDetailCard(
                band = band,
                isSelected = isSelected,
                isLiveServing = isLiveServing,
                onToggle = { checked ->
                    draftSelectedBands = if (checked) {
                        draftSelectedBands + band.id
                    } else {
                        draftSelectedBands - band.id
                    }
                }
            )
        }

        // 5. Transparent Android Modem Constraint Notice
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "ملاحظة تقنية: يطبّق أندرويد قفل الجيل (5G/4G) مباشرة عند توفر صلاحيات المشغل أو ADB، بينما يتطلب القفل الصامت لتردد محدد (EARFCN/Band Mask) قائمة مهندس المودم الخاصة بالشركة المصنّعة أو صلاحيات النظام.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyBandDetailCard(
    band: FrequencyBandSpec,
    isSelected: Boolean,
    isLiveServing: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val telemetryColors = LocalTelemetryColors.current
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isLiveServing -> telemetryColors.excellent.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        onClick = { onToggle(!isSelected) }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // Top Row: Band Title, Tech Badge, Live Serving Badge, and Selection Checkbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = band.id,
                            style = TabularMonoStyle.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = band.frequencyMhz,
                            style = TabularMonoStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = band.technology,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${band.title} • ${band.arfcnRange}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isLiveServing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = telemetryColors.excellent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, telemetryColors.excellent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "متصل بهذا النطاق حالياً",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = telemetryColors.excellent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("band_lock_toggle_${band.id}")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Range & Penetration vs Speed & Capacity Bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BandCharacteristicMeter(
                    label = "المدى والاختراق",
                    progress = band.rangeScore,
                    color = telemetryColors.excellent,
                    modifier = Modifier.weight(1f)
                )
                BandCharacteristicMeter(
                    label = "السرعة والسعة",
                    progress = band.speedScore,
                    color = telemetryColors.good,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "الأنسب لـ: ${band.bestFor}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))

            // Pros Section (المميزات)
            Text(
                text = "المميزات:",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = telemetryColors.excellent
            )
            Spacer(modifier = Modifier.height(4.dp))
            band.pros.forEach { pro ->
                BandBulletRow(
                    text = pro,
                    icon = Icons.Rounded.CheckCircle,
                    tint = telemetryColors.excellent
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Cons Section (العيوب)
            Text(
                text = "العيوب:",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = telemetryColors.fair
            )
            Spacer(modifier = Modifier.height(4.dp))
            band.cons.forEach { con ->
                BandBulletRow(
                    text = con,
                    icon = Icons.Rounded.WarningAmber,
                    tint = telemetryColors.fair
                )
            }
        }
    }
}

@Composable
private fun BandCharacteristicMeter(
    label: String,
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${(progress * 100).toInt()}%",
                style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

@Composable
private fun BandBulletRow(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
