package com.phoneuse.i18n

/**
 * Hindi text for [tr], used when the phone's language is Hindi. Every key is the exact English string the code
 * passes to [tr]; a string with no entry stays English, so the app never shows a blank.
 */
object HindiStrings {
    private val exact: Map<String, String> = mapOf(
        // API key test
        "Test" to "टेस्ट करें",
        "Testing…" to "टेस्ट हो रहा है…",
        "Enter the API key first" to "पहले API key डालें",
        "Works!" to "सफल!",
        "The API key was refused" to "API key गलत है, मंज़ूर नहीं हुई",
        "No credit left on this account" to "इस अकाउंट में क्रेडिट नहीं बचा",
        "Address or model not found" to "पता या मॉडल नहीं मिला",
        "Too many requests, or the limit is used up" to "बहुत ज़्यादा रिक्वेस्ट या लिमिट खत्म",
        "The server returned an error" to "सर्वर से error आया",
        "Enter the server address first" to "पहले सर्वर का पता डालें",
        "No internet, or the server did not answer" to "इंटरनेट नहीं है या सर्वर ने जवाब नहीं दिया",
        "No model found. Pick one from the model menu in the chat screen, then test again." to
            "कोई मॉडल नहीं मिला। चैट स्क्रीन के मॉडल मेन्यू से एक चुनें, फिर दोबारा टेस्ट करें।",
        // Wake word
        "Hey assistant (wake word)" to "“हे असिस्टेंट” (वेक वर्ड)",
        "Say “Hey” and the name, then what to do. Keeps listening in the background and uses battery." to
            "“हे” और नाम बोलें, फिर काम बताएँ। बैकग्राउंड में सुनता रहता है और बैटरी खर्च करता है।",
        "Assistant name" to "असिस्टेंट का नाम",
        "Name, e.g. Praveen" to "नाम, जैसे प्रवीण",
        "Use a name with at least two consonants, e.g. Praveen" to "कम से कम दो व्यंजन वाला नाम रखें, जैसे प्रवीण",
        "Allow the microphone to use the wake word" to "वेक वर्ड के लिए माइक की अनुमति दें",
        "Wake word stopped: voice recognition isn't working" to "वेक वर्ड बंद हुआ: आवाज़ पहचान काम नहीं कर रही",
        "Wake word" to "वेक वर्ड",
        "Say it, then what to do" to "पहले नाम बोलें, फिर काम",
        "Stop" to "रोकें",
        // Common
        "Save" to "सेव करें",
        "Saved" to "सेव हो गया",
        "Close" to "बंद करें",
        "Back" to "वापस",
        "Settings" to "सेटिंग्स",
        "Usage" to "उपयोग",
        "Theme" to "थीम",
        "Text size" to "अक्षर का आकार",
        "Speak by voice" to "आवाज़ से बोलें",
        "Device language" to "फ़ोन की भाषा",
        "Display and voice" to "डिस्प्ले और आवाज़",
        "Read answers aloud" to "जवाब बोलकर सुनाएँ",
        "Web search" to "वेब सर्च",
        "Use memory" to "मेमोरी इस्तेमाल करें",
        "API key" to "API key",
        "Phone permissions" to "फ़ोन की अनुमतियाँ",
        "Other" to "अन्य",
        "Online services" to "ऑनलाइन सर्विस",
        "On this phone" to "इस फ़ोन पर",
        "OpenAI-compatible API" to "OpenAI-compatible API",
        "The key is stored encrypted on this device." to "key इस फ़ोन में एन्क्रिप्ट करके रखी जाती है।",
        "Next, choose a model from the model menu on the chat screen." to "अब चैट स्क्रीन के मॉडल मेन्यू से मॉडल चुनें।",
    )

    fun translate(en: String): String = exact[en] ?: en
}
