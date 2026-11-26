package com.example.data.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

private const val TAG = "OpenRouterApiClient"

class OpenRouterApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateChatCompletion(
        apiKey: String,
        model: String,
        prompt: String,
        languageCode: String = "ar"
    ): String = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank() || trimmedKey == "your_openrouter_api_key_here") {
            return@withContext msgMissingKey(languageCode)
        }

        val requestBodyJson = JSONObject().apply {
            put("model", model.ifBlank { "meta-llama/llama-3.3-70b-instruct" })
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val body = requestBodyJson.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer $trimmedKey")
            .header("HTTP-Referer", "https://aistudio.google.com")
            .header("X-Title", "NetControl")
            .post(body)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val responseBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = try {
                        val errJson = JSONObject(responseBody)
                        errJson.optJSONObject("error")?.optString("message") ?: responseBody
                    } catch (_: Exception) {
                        responseBody
                    }
                    Log.e(TAG, "OpenRouter API error HTTP ${response.code}: $errMsg")
                    return@withContext msgHttpError(languageCode, response.code, errMsg)
                }

                val json = JSONObject(responseBody)
                val choices = json.optJSONArray("choices")
                if (choices != null && choices.length() > 0) {
                    val firstChoice = choices.getJSONObject(0)
                    val message = firstChoice.optJSONObject("message")
                    message?.optString("content") ?: when (languageCode) {
                        "en" -> "No text returned in response."
                        "zh" -> "响应中未返回文本内容。"
                        "ru" -> "Ответ не содержит текста."
                        "hi" -> "प्रतिक्रिया में कोई पाठ प्राप्त नहीं हुआ।"
                        "es" -> "No se devolvió texto en la respuesta."
                        "tr" -> "Yanıtta metin döndürülmedi."
                        "fr" -> "Aucun texte renvoyé dans la réponse."
                        else -> "لم يتم إرجاع نص في الرد."
                    }
                } else {
                    when (languageCode) {
                        "en" -> "No results received from OpenRouter model."
                        "zh" -> "未从 OpenRouter 模型收到任何结果。"
                        "ru" -> "Нет результатов от модели OpenRouter."
                        "hi" -> "OpenRouter मॉडल से कोई परिणाम प्राप्त नहीं हुआ।"
                        "es" -> "No se recibieron resultados del modelo OpenRouter."
                        "tr" -> "OpenRouter modelinden sonuç alınamadı."
                        "fr" -> "Aucun résultat reçu du modèle OpenRouter."
                        else -> "لم يتم استلام أي نتائج من نموذج OpenRouter."
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calling OpenRouter API", e)
            when (languageCode) {
                "en" -> "Error connecting to OpenRouter: ${e.localizedMessage ?: "Network error"}"
                "zh" -> "连接 OpenRouter 时出错: ${e.localizedMessage ?: "网络错误"}"
                "ru" -> "Ошибка подключения к OpenRouter: ${e.localizedMessage ?: "Ошибка сети"}"
                "hi" -> "OpenRouter से जुड़ने में त्रुटि: ${e.localizedMessage ?: "नेटवर्क त्रुटि"}"
                "es" -> "Error al conectar con OpenRouter: ${e.localizedMessage ?: "Error de red"}"
                "tr" -> "OpenRouter bağlantı hatası: ${e.localizedMessage ?: "Ağ hatası"}"
                "fr" -> "Erreur de connexion à OpenRouter : ${e.localizedMessage ?: "Erreur réseau"}"
                else -> "حدث خطأ أثناء الاتصال بـ OpenRouter: ${e.localizedMessage ?: "خطأ في الشبكة"}"
            }
        }
    }

    fun generateChatCompletionStream(
        apiKey: String,
        model: String,
        prompt: String,
        languageCode: String = "ar"
    ): Flow<String> = flow {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank() || trimmedKey == "your_openrouter_api_key_here") {
            emit(msgMissingKey(languageCode))
            return@flow
        }

        val requestBodyJson = JSONObject().apply {
            put("model", model.ifBlank { "meta-llama/llama-3.3-70b-instruct" })
            put("stream", true)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val body = requestBodyJson.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer $trimmedKey")
            .header("HTTP-Referer", "https://aistudio.google.com")
            .header("X-Title", "NetControl")
            .post(body)
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty()
                    emit(msgHttpError(languageCode, response.code, err))
                    return@use
                }

                val source = response.body?.byteStream() ?: return@use
                val reader = BufferedReader(InputStreamReader(source))
                val accumulated = StringBuilder()

                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val currentLine = line?.trim().orEmpty()
                    if (currentLine.isEmpty() || currentLine.startsWith(":")) continue
                    if (currentLine.startsWith("data: ")) {
                        val data = currentLine.removePrefix("data: ").trim()
                        if (data == "[DONE]") break
                        try {
                            val chunkJson = JSONObject(data)
                            val choices = chunkJson.optJSONArray("choices")
                            if (choices != null && choices.length() > 0) {
                                val delta = choices.getJSONObject(0).optJSONObject("delta")
                                val text = delta?.optString("content").orEmpty()
                                if (text.isNotEmpty()) {
                                    accumulated.append(text)
                                    emit(accumulated.toString())
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Streaming from OpenRouter failed", e)
            val errMsg = when (languageCode) {
                "en" -> "Error streaming response from OpenRouter: ${e.localizedMessage}"
                "zh" -> "OpenRouter 流式响应出错: ${e.localizedMessage}"
                "ru" -> "Ошибка потокового ответа OpenRouter: ${e.localizedMessage}"
                "hi" -> "OpenRouter स्ट्रीमिंग त्रुटि: ${e.localizedMessage}"
                "es" -> "Error en transmisión de OpenRouter: ${e.localizedMessage}"
                "tr" -> "OpenRouter akış yanıtı hatası: ${e.localizedMessage}"
                "fr" -> "Erreur de flux OpenRouter : ${e.localizedMessage}"
                else -> "حدث خطأ أثناء تدفق رد OpenRouter: ${e.localizedMessage}"
            }
            emit(errMsg)
        }
    }.flowOn(Dispatchers.IO)

    private fun msgMissingKey(languageCode: String): String = when (languageCode) {
        "en" -> "Please enter a valid OpenRouter API key in Settings or the Secrets panel."
        "zh" -> "请在设置或 Secrets 面板中输入有效的 OpenRouter API 密钥。"
        "ru" -> "Введите действительный ключ OpenRouter API в настройках или панели Secrets."
        "hi" -> "कृपया सेटिंग्स या Secrets पैनल में मान्य OpenRouter API कुंजी दर्ज करें।"
        "es" -> "Introduce una clave API válida de OpenRouter en Ajustes o en el panel Secrets."
        "tr" -> "Lütfen Ayarlar veya Secrets panelinden geçerli bir OpenRouter API anahtarı girin."
        "fr" -> "Veuillez saisir une clé API OpenRouter valide dans Paramètres ou le panneau Secrets."
        else -> "يرجى إدخال مفتاح OpenRouter API صالح في الإعدادات أو لوحة الأسرار."
    }

    private fun msgHttpError(languageCode: String, code: Int, errMsg: String): String = when (languageCode) {
        "en" -> "Failed to connect to OpenRouter ($code): $errMsg"
        "zh" -> "连接 OpenRouter 失败 ($code): $errMsg"
        "ru" -> "Не удалось подключиться к OpenRouter ($code): $errMsg"
        "hi" -> "OpenRouter से कनेक्ट करने में विफल ($code): $errMsg"
        "es" -> "Fallo al conectar con OpenRouter ($code): $errMsg"
        "tr" -> "OpenRouter bağlantısı başarısız ($code): $errMsg"
        "fr" -> "Échec de connexion à OpenRouter ($code) : $errMsg"
        else -> "فشل الاتصال بـ OpenRouter ($code): $errMsg"
    }
}
