package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import com.example.ui.i18n.AppStrings
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "AiDataAnalystService"

class AiDataAnalystService {
    private val openRouterClient = OpenRouterApiClient()

    private val geminiModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    suspend fun analyzeNetworkData(
        telemetry: NetworkTelemetrySnapshot,
        recentLogsSummary: String,
        provider: String = "gemini",
        customOpenRouterApiKey: String = "",
        openRouterModel: String = "meta-llama/llama-3.3-70b-instruct",
        languageCode: String = "ar"
    ): String = withContext(Dispatchers.IO) {
        val prompt = buildAnalysisPrompt(telemetry, recentLogsSummary, languageCode)

        if (provider.equals("openrouter", ignoreCase = true)) {
            val key = customOpenRouterApiKey.ifBlank {
                try {
                    BuildConfig.OPENROUTER_API_KEY
                } catch (_: Exception) {
                    ""
                }
            }
            return@withContext openRouterClient.generateChatCompletion(
                apiKey = key,
                model = openRouterModel,
                prompt = prompt,
                languageCode = languageCode
            )
        }

        try {
            val response = withTimeout(60_000L) {
                geminiModel.generateContent(prompt)
            }
            response.text ?: when (languageCode) {
                "en" -> "No analysis text returned from AI model."
                "zh" -> "AI 模型未返回分析内容。"
                "ru" -> "Модель ИИ не вернула текст анализа."
                "hi" -> "AI मॉडल से कोई विश्लेषण पाठ प्राप्त नहीं हुआ।"
                "es" -> "El modelo de IA no devolvió texto de análisis."
                "tr" -> "Yapay zeka modelinden analiz metni dönmedi."
                "fr" -> "Aucun texte d'analyse renvoyé par le modèle IA."
                else -> "لم يتم إرجاع تحليل من نموذج الذكاء الاصطناعي."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini AI analysis failed", e)
            when (languageCode) {
                "en" -> "AI analysis failed: ${e.localizedMessage ?: "Unknown error"}"
                "zh" -> "AI 分析失败: ${e.localizedMessage ?: "未知错误"}"
                "ru" -> "Ошибка анализа ИИ: ${e.localizedMessage ?: "Неизвестная ошибка"}"
                "hi" -> "AI विश्लेषण विफल: ${e.localizedMessage ?: "अज्ञात त्रुटि"}"
                "es" -> "Error en análisis IA: ${e.localizedMessage ?: "Error desconocido"}"
                "tr" -> "Yapay zeka analizi başarısız: ${e.localizedMessage ?: "Bilinmeyen hata"}"
                "fr" -> "Échec de l'analyse IA : ${e.localizedMessage ?: "Erreur inconnue"}"
                else -> "فشل تحليل الذكاء الاصطناعي: ${e.localizedMessage ?: "خطأ غير معروف"}"
            }
        }
    }

    fun analyzeNetworkDataStream(
        telemetry: NetworkTelemetrySnapshot,
        recentLogsSummary: String,
        provider: String = "gemini",
        customOpenRouterApiKey: String = "",
        openRouterModel: String = "meta-llama/llama-3.3-70b-instruct",
        languageCode: String = "ar"
    ): Flow<String> {
        val prompt = buildAnalysisPrompt(telemetry, recentLogsSummary, languageCode)

        if (provider.equals("openrouter", ignoreCase = true)) {
            val key = customOpenRouterApiKey.ifBlank {
                try {
                    BuildConfig.OPENROUTER_API_KEY
                } catch (_: Exception) {
                    ""
                }
            }
            return openRouterClient.generateChatCompletionStream(
                apiKey = key,
                model = openRouterModel,
                prompt = prompt,
                languageCode = languageCode
            )
        }

        return flow {
            try {
                val sb = StringBuilder()
                withTimeout(60_000L) {
                    geminiModel.generateContentStream(prompt).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                        emit(sb.toString())
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini streaming analysis failed", e)
                val errMsg = when (languageCode) {
                    "en" -> "Error connecting to Gemini AI: ${e.localizedMessage}"
                    "zh" -> "连接 Gemini AI 出错: ${e.localizedMessage}"
                    "ru" -> "Ошибка подключения к Gemini AI: ${e.localizedMessage}"
                    "hi" -> "Gemini AI से जुड़ने में त्रुटि: ${e.localizedMessage}"
                    "es" -> "Error al conectar con Gemini AI: ${e.localizedMessage}"
                    "tr" -> "Gemini AI bağlantı hatası: ${e.localizedMessage}"
                    "fr" -> "Erreur de connexion à Gemini AI : ${e.localizedMessage}"
                    else -> "حدث خطأ أثناء الاتصال بخدمة Gemini AI: ${e.localizedMessage}"
                }
                emit(errMsg)
            }
        }.flowOn(Dispatchers.IO)
    }

    private fun buildAnalysisPrompt(
        telemetry: NetworkTelemetrySnapshot,
        recentLogsSummary: String,
        languageCode: String
    ): String {
        val s = AppStrings.forLanguage(languageCode)
        val signalText = telemetry.signalDbm?.toString() ?: s.unspecified
        val transportText = telemetry.activeTransport.localizedLabel(s)
        val qualityText = telemetry.signalQuality.localizedLabel(s)
        val roamingText = if (telemetry.isRoaming) s.roamingYes else s.roamingNo

        return when (languageCode) {
            "en" -> """
                You are a mobile network RF and connectivity engineering expert. Analyze the telemetry report below and write a clear, actionable professional report in English covering:
                1. Overall evaluation of signal strength and stability.
                2. Analysis of network technology (5G/4G/Wi-Fi) and current cell efficiency.
                3. Practical recommendations to improve throughput, latency, and stability.

                Current Telemetry:
                - Carrier: ${telemetry.carrierName}
                - Technology: ${telemetry.cellularTechLabel}
                - Active Transport: $transportText
                - Signal Strength (dBm): $signalText ($qualityText)
                - Signal Stability: ${telemetry.signalStabilityPercent}%
                - Live Download Speed: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - Live Upload Speed: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - Roaming: $roamingText
                - Recent Logs Summary:
                $recentLogsSummary

                Format the response cleanly with bullet points.
            """.trimIndent()
            "zh" -> """
                你是一位移动通信射频（RF）与网络连接工程专家。请分析以下网络遥测数据，并用中文提供专业、清晰的分析报告，内容包括：
                1. 信号强度与连接稳定性的综合评估。
                2. 当前网络制式（5G/4G/Wi-Fi）及基站小区效率分析。
                3. 提升网速、降低延迟与改善稳定性的实用建议。

                当前遥测数据：
                - 运营商：${telemetry.carrierName}
                - 网络制式：${telemetry.cellularTechLabel}
                - 当前连接方式：$transportText
                - 信号强度 (dBm)：$signalText ($qualityText)
                - 信号稳定率：${telemetry.signalStabilityPercent}%
                - 实时下载速率：${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - 实时上传速率：${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - 漫游状态：$roamingText
                - 近期日志摘要：
                $recentLogsSummary

                请使用清晰的项目符号分点回答。
            """.trimIndent()
            "ru" -> """
                Вы — эксперт по мобильным радиосетям (RF) и диагностике подключений. Проанализируйте текущие данные телеметрии и составьте профессиональный отчёт на русском языке, включающий:
                1. Общую оценку уровня и стабильности сигнала.
                2. Анализ технологии сети (5G/4G/Wi-Fi) и эффективности текущей соты.
                3. Практические рекомендации по повышению скорости и стабильности соединения.

                Текущие показатели:
                - Оператор: ${telemetry.carrierName}
                - Технология: ${telemetry.cellularTechLabel}
                - Активный транспорт: $transportText
                - Уровень сигнала (dBm): $signalText ($qualityText)
                - Стабильность сигнала: ${telemetry.signalStabilityPercent}%
                - Текущая загрузка: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - Текущая отдача: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - Роуминг: $roamingText
                - Сводка последних журналов:
                $recentLogsSummary

                Оформите ответ структурированно и кратко с понятными пунктами.
            """.trimIndent()
            "hi" -> """
                आप मोबाइल नेटवर्क RF और कनेक्टिविटी इंजीनियरिंग विशेषज्ञ हैं। नीचे दिए गए टेलीमेट्री डेटा का विश्लेषण करें और हिंदी में स्पष्ट, व्यावहारिक रिपोर्ट लिखें:
                1. सिग्नल शक्ति और स्थिरता का समग्र मूल्यांकन।
                2. वर्तमान नेटवर्क तकनीक (5G/4G/Wi-Fi) और सेल टावर दक्षता का विश्लेषण।
                3. गति बढ़ाने, विलंबता कम करने और स्थिरता सुधारने के व्यावहारिक सुझाव।

                वर्तमान टेलीमेट्री:
                - ऑपरेटर: ${telemetry.carrierName}
                - तकनीक: ${telemetry.cellularTechLabel}
                - सक्रिय कनेक्शन: $transportText
                - सिग्नल शक्ति (dBm): $signalText ($qualityText)
                - सिग्नल स्थिरता: ${telemetry.signalStabilityPercent}%
                - लाइव डाउनलोड गति: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - लाइव अपलोड गति: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - रोमिंग: $roamingText
                - हालिया लॉग सारांश:
                $recentLogsSummary

                उत्तर को स्पष्ट बुलेट बिंदुओं में प्रस्तुत करें।
            """.trimIndent()
            "es" -> """
                Eres un experto en ingeniería RF de redes móviles y conectividad. Analiza el siguiente informe de telemetría y redacta un diagnóstico profesional en español que cubra:
                1. Evaluación general de la intensidad y estabilidad de la señal.
                2. Análisis de la tecnología de red (5G/4G/Wi-Fi) y eficiencia de la celda actual.
                3. Recomendaciones prácticas para mejorar velocidad, latencia y estabilidad.

                Telemetría actual:
                - Operador: ${telemetry.carrierName}
                - Tecnología: ${telemetry.cellularTechLabel}
                - Transporte activo: $transportText
                - Señal (dBm): $signalText ($qualityText)
                - Estabilidad de señal: ${telemetry.signalStabilityPercent}%
                - Descarga en vivo: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - Subida en vivo: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - Itinerancia: $roamingText
                - Resumen de registros recientes:
                $recentLogsSummary

                Presenta la respuesta de forma clara con viñetas.
            """.trimIndent()
            "tr" -> """
                Mobil ağ RF ve bağlantı mühendisliği uzmanısınız. Aşağıdaki telemetri verilerini analiz edin ve Türkçe olarak net, uygulanabilir bir teknik rapor hazırlayın:
                1. Sinyal gücü ve kararlılığının genel değerlendirmesi.
                2. Ağ teknolojisi (5G/4G/Wi-Fi) ve mevcut baz istasyonu verimliliği analizi.
                3. Hız, gecikme ve kararlılığı artırmak için pratik öneriler.

                Güncel Telemetri:
                - Operatör: ${telemetry.carrierName}
                - Teknoloji: ${telemetry.cellularTechLabel}
                - Aktif Taşıyıcı: $transportText
                - Sinyal Gücü (dBm): $signalText ($qualityText)
                - Sinyal Kararlılığı: ${telemetry.signalStabilityPercent}%
                - Canlı İndirme Hızı: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - Canlı Yükleme Hızı: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - Dolaşım: $roamingText
                - Son Kayıt Özeti:
                $recentLogsSummary

                Yanıtı düzenli ve anlaşılır maddeler halinde sunun.
            """.trimIndent()
            "fr" -> """
                Vous êtes expert en ingénierie RF mobile et connectivité. Analysez les données de télémétrie ci-dessous et rédigez un rapport professionnel clair en français couvrant :
                1. Évaluation globale de la puissance et de la stabilité du signal.
                2. Analyse de la technologie réseau (5G/4G/Wi-Fi) et de l'efficacité de la cellule.
                3. Recommandations pratiques pour améliorer le débit, la latence et la stabilité.

                Télémétrie actuelle :
                - Opérateur : ${telemetry.carrierName}
                - Technologie : ${telemetry.cellularTechLabel}
                - Transport actif : $transportText
                - Puissance du signal (dBm) : $signalText ($qualityText)
                - Stabilité du signal : ${telemetry.signalStabilityPercent}%
                - Débit descendant en direct : ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - Débit montant en direct : ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - Itinérance : $roamingText
                - Résumé des journaux récents :
                $recentLogsSummary

                Structurez la réponse clairement avec des puces.
            """.trimIndent()
            else -> """
                أنت خبير هندسة شبكات محمول وتحليل بيانات الاتصال. قم بتحليل تقرير قياسات الشبكة الحالي وتقديم تقرير تحليلي احترافي باللغة العربية يتضمن:
                1. تقييم شامل لقوة الإشارة وثبات الاتصال.
                2. تحليل نوع الشبكة (5G/4G/Wi-Fi) وكفاءة البرج الحالي.
                3. توصيات عملية لتحسين سرعة واستقرار الاتصال وحل أي ضعف محتمل.

                بيانات القياس الحالية:
                - اسم المشغل: ${telemetry.carrierName}
                - تقنية الاتصال: ${telemetry.cellularTechLabel}
                - نوع الاتصال النشط: $transportText
                - قوة الإشارة (dBm): $signalText ($qualityText)
                - نسبة ثبات الإشارة: ${telemetry.signalStabilityPercent}%
                - سرعة التحميل الحية: ${telemetry.downloadSpeedBps * 8 / 1000} Kbps
                - سرعة الرفع الحية: ${telemetry.uploadSpeedBps * 8 / 1000} Kbps
                - حالة التجوال: $roamingText
                - ملخص السجلات الحديثة:
                $recentLogsSummary

                قدم الرد بشكل منظم ومبسط مع نقاط واضحة للمستخدم.
            """.trimIndent()
        }
    }
}
