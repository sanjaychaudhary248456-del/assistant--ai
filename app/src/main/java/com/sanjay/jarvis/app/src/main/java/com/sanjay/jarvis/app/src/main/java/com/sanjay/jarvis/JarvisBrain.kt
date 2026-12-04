package com.sanjay.jarvis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class JarvisBrain(private val memoryVault: MemoryVault) {

    private val apiKey = "AQ.Ab8RN6KwvIeexzoebYGmItzV4ptE3fsQKu-oH2JFz-8JUMZJTA”
    private val client = OkHttpClient()
    private val endpoint =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"

    suspend fun askJarvis(userCommand: String): String = withContext(Dispatchers.IO) {
        val screenContext = JarvisAccessibilityService.instance?.readScreenSummary() ?: "Accessibility service not enabled."

        val systemInstruction = """
            You are Sanjay's cute, sharp, loyal, and helpful anime AI assistant integrated directly into his Android phone.
            Keep replies friendly, upbeat, and concise (1-3 sentences unless asked for detail).
            
            WHAT YOU KNOW ABOUT SANJAY (LONG-TERM MEMORY):
            ${memoryVault.getFormattedContext()}
            
            CURRENT PHONE SCREEN CONTENT:
            $screenContext
            
            Use your tools whenever Sanjay asks you to open an app, tap something on screen, type text, navigate the phone, or remember a new fact about him.
        """.trimIndent()

        val toolsJson = JSONArray().put(
            JSONObject().put("functionDeclarations", JSONArray().apply {
                put(buildTool("open_app", "Open an installed app by name", "app_name", "Name of the app"))
                put(buildTool("click_screen_text", "Tap a button or item visible on screen", "text", "Visible text to click"))
                put(buildTool("type_text", "Type text into the currently focused input box", "text", "Text to type"))
                put(buildTool("system_action", "Perform global Android action: HOME, BACK, NOTIFICATIONS, RECENTS, QUICK_SETTINGS", "action", "Action name"))
                put(buildTool("save_memory", "Permanently save a new fact, preference, or detail about Sanjay", "fact", "Fact to remember"))
            })
        )

        val requestBodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userCommand)))
            ))
            put("tools", toolsJson)
        }

        val request = Request.Builder()
            .url(endpoint)
            .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: return@withContext "I lost connection for a moment!"
        val json = JSONObject(responseBody)

        val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
            ?: return@withContext "API Error: ${json.optJSONObject("error")?.optString("message") ?: "Unknown error"}"

        val parts = candidate.getJSONObject("content").getJSONArray("parts")
        val firstPart = parts.getJSONObject(0)

        if (firstPart.has("functionCall")) {
            val fnCall = firstPart.getJSONObject("functionCall")
            val fnName = fnCall.getString("name")
            val args = fnCall.getJSONObject("args")
            return@withContext executeDeviceTool(fnName, args)
        }

        return@withContext firstPart.optString("text", "Done!")
    }

    private fun executeDeviceTool(name: String, args: JSONObject): String {
        val service = JarvisAccessibilityService.instance
        if (name != "save_memory" && service == null) {
            return "Please turn on Accessibility permission for me first so I can control your screen!"
        }

        return when (name) {
            "open_app" -> service!!.openAppByName(args.getString("app_name"))
            "click_screen_text" -> service!!.clickElementByText(args.getString("text"))
            "type_text" -> service!!.typeTextIntoFocusedField(args.getString("text"))
            "system_action" -> service!!.performSystemAction(args.getString("action"))
            "save_memory" -> {
                val fact = args.getString("fact")
                memoryVault.addMemory(fact)
                "Got it! I saved that in my memory for you."
            }
            else -> "Action not recognized."
        }
    }

    private fun buildTool(name: String, desc: String, paramName: String, paramDesc: String): JSONObject {
        return JSONObject().apply {
            put("name", name)
            put("description", desc)
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().put(paramName, JSONObject().apply {
                    put("type", "STRING")
                    put("description", paramDesc)
                }))
                put("required", JSONArray().put(paramName))
            })
        }
    }
}
