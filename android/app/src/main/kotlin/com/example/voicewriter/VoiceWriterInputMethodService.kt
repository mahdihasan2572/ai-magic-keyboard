package com.example.voicewriter

import android.content.Context
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class VoiceWriterInputMethodService : InputMethodService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var targetLang = "বাংলা"
    private var mode = "গুছিয়ে"

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0A241E"))
            setPadding(16, 14, 16, 14)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "Ai Magic Keyboard"
            setTextColor(Color.parseColor("#E5A93C"))
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val langBtn = Button(this).apply {
            text = "ভাষা: $targetLang"
            textSize = 12f
            setOnClickListener {
                targetLang = when (targetLang) {
                    "বাংলা" -> "English"
                    "English" -> "আরবি"
                    else -> "বাংলা"
                }
                text = "ভাষা: $targetLang"
            }
        }

        val modeBtn = Button(this).apply {
            text = mode
            textSize = 12f
            setOnClickListener {
                mode = if (mode == "গুছিয়ে") "হুবহু" else "গুছিয়ে"
                text = mode
            }
        }

        header.addView(title)
        header.addView(langBtn)
        header.addView(modeBtn)

        val draftBox = EditText(this).apply {
            hint = "নোট বা খসড়া এখানে লিখুন/পেস্ট করুন..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9FB8B0"))
            setBackgroundColor(Color.parseColor("#11352C"))
            setPadding(14, 10, 14, 10)
            minLines = 2
            maxLines = 3
        }

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 8)
        }

        val aiBtn = Button(this).apply {
            text = "AI লিখুন"
            setBackgroundColor(Color.parseColor("#E5A93C"))
            setTextColor(Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val insertDraftBtn = Button(this).apply {
            text = "সরাসরি বসান"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val txt = draftBox.text.toString()
                if (txt.isNotEmpty()) {
                    currentInputConnection?.commitText(txt, 1)
                }
            }
        }

        val backBtn = Button(this).apply {
            text = "⌫"
            setOnClickListener {
                val ic: InputConnection? = currentInputConnection
                ic?.deleteSurroundingText(1, 0)
            }
        }

        val spaceBtn = Button(this).apply {
            text = "Space"
            setOnClickListener {
                currentInputConnection?.commitText(" ", 1)
            }
        }

        val enterBtn = Button(this).apply {
            text = "↵"
            setOnClickListener {
                currentInputConnection?.commitText("\n", 1)
            }
        }

        val statusText = TextView(this).apply {
            text = "রেডি — অ্যাপে গিয়ে API Key সেভ থাকলে AI লিখুন চাপুন।"
            setTextColor(Color.parseColor("#CFE3DC"))
            textSize = 12f
        }

        aiBtn.setOnClickListener {
            val raw = draftBox.text.toString().trim()
            if (raw.isEmpty()) {
                statusText.text = "আগে বক্সে কিছু লেখা বা পেস্ট করুন।"
                return@setOnClickListener
            }
            statusText.text = "Gemini প্রসেস করছে..."
            Thread {
                val result = callGemini(raw, targetLang, mode)
                mainHandler.post {
                    if (result.startsWith("ERROR:")) {
                        statusText.text = result.removePrefix("ERROR:")
                    } else {
                        currentInputConnection?.commitText(result, 1)
                        draftBox.setText("")
                        statusText.text = "লেখা ইনপুটে বসে গেছে।"
                    }
                }
            }.start()
        }

        actionRow.addView(aiBtn)
        actionRow.addView(insertDraftBtn)

        val keysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 4)
        }
        keysRow.addView(spaceBtn)
        keysRow.addView(backBtn)
        keysRow.addView(enterBtn)

        root.addView(header)
        root.addView(draftBox)
        root.addView(actionRow)
        root.addView(keysRow)
        root.addView(statusText)

        val scroll = ScrollView(this)
        scroll.addView(root)
        return scroll
    }

    private fun loadActiveApiKey(): String? {
        val flutterPrefs = getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)
        val rawList = flutterPrefs.getString("flutter.gemini_api_keys", null) ?: return null
        val activeIndex = flutterPrefs.getLong("flutter.active_key_index", 0L).toInt()
        return try {
            val arr = JSONArray(rawList)
            if (arr.length() == 0) return null
            val safeIdx = if (activeIndex in 0 until arr.length()) activeIndex else 0
            arr.optString(safeIdx, "").trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun callGemini(text: String, lang: String, mode: String): String {
        val apiKey = loadActiveApiKey()
            ?: return "ERROR:আগে Ai Magic Keyboard অ্যাপ খুলে API Key সেভ করুন।"

        val instruction = if (mode == "হুবহু") {
            "শুধু বিরামচিহ্ন ও বানান ঠিক করে মূল বক্তব্য হুবহু রাখো।"
        } else {
            "ভুল ও বাড়তি শব্দ বাদ দিয়ে পরিষ্কার, সাবলীল ও গোছানো বাক্যে লেখো।"
        }
        val prompt = "নিচের লেখাটি $lang ভাষায় রূপান্তর করো। নির্দেশনা: $instruction\n\nলেখা:\n$text"

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
                connectTimeout = 20000
                readTimeout = 25000
            }

            val body = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", prompt) })
                        })
                    })
                })
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            conn.disconnect()

            if (code !in 200..299) {
                return "ERROR:API ত্রুটি ($code)"
            }

            val json = JSONObject(responseText)
            val candidates = json.optJSONArray("candidates")
            val content = candidates?.optJSONObject(0)?.optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            val out = parts?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
            if (out.isEmpty()) "ERROR:খালি উত্তর এসেছে।" else out
        } catch (e: Exception) {
            "ERROR:নেটওয়ার্ক বা API সমস্যা: ${e.message ?: "অজানা"}"
        }
    }
}
