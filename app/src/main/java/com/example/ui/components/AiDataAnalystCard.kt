package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.appStrings
import com.example.ui.theme.LocalTelemetryColors

@Composable
fun AiDataAnalystCard(
    isAnalyzing: Boolean,
    aiReport: String,
    aiProvider: String,
    openRouterModel: String,
    onSetAiProvider: (String) -> Unit,
    onRunAiAnalysis: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOpenRouter = aiProvider.equals("openrouter", ignoreCase = true)
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current

    NocHudCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
    ) {
        NocSectionHeader(
            title = s.aiCardTitle,
            subtitle = if (isOpenRouter) "${s.aiOpenRouterSubtitlePrefix} ($openRouterModel)" else s.aiGeminiSubtitle,
            icon = if (isOpenRouter) Icons.Rounded.Hub else Icons.Rounded.AutoAwesome,
            iconTint = MaterialTheme.colorScheme.primary,
            trailing = {
                Button(
                    onClick = onRunAiAnalysis,
                    enabled = !isAnalyzing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("run_ai_analysis_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = if (isAnalyzing) s.aiAnalyzingBtn else s.aiAnalyzeNowBtn)
                }
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // AI Provider selector chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.aiEngineLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FilterChip(
                selected = !isOpenRouter,
                onClick = { onSetAiProvider("gemini") },
                label = { Text("Google Gemini") },
                modifier = Modifier.testTag("ai_provider_gemini_chip")
            )
            FilterChip(
                selected = isOpenRouter,
                onClick = { onSetAiProvider("openrouter") },
                label = { Text("OpenRouter API") },
                modifier = Modifier.testTag("ai_provider_openrouter_chip")
            )
        }

        if (isAnalyzing) {
            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(4.dp))
        }

        if (aiReport.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = telemetryColors.hudPanel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Text(
                        text = "${s.aiReportTitlePrefix} (${if (isOpenRouter) "OpenRouter" else "Gemini"}):",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = aiReport,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
