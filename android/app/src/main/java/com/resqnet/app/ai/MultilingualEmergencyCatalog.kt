package com.resqnet.app.ai

import com.resqnet.app.domain.model.EmergencyCategory
import java.util.Locale

data class EmergencyTemplate(
    val id: String,
    val title: String,
    val body: String,
    val category: EmergencyCategory
)

object MultilingualEmergencyCatalog {
    val supportedLanguages: Map<String, String> = linkedMapOf(
        "en" to "English",
        "hi" to "हिन्दी (Hindi)",
        "kn" to "ಕನ್ನಡ (Kannada)",
        "ta" to "தமிழ் (Tamil)",
        "te" to "తెలుగు (Telugu)",
        "ml" to "മലയാളം (Malayalam)"
    )

    private val phrases: Map<String, Map<String, String>> = mapOf(
        "sos_sent" to mapOf(
            "en" to "Emergency SOS sent offline. Stay calm and conserve battery.",
            "hi" to "आपातकालीन SOS ऑफलाइन भेजा गया। शांत रहें और बैटरी बचाएं।",
            "kn" to "ತುರ್ತು SOS ಆಫ್‌ಲೈನ್‌ನಲ್ಲಿ ಕಳುಹಿಸಲಾಗಿದೆ. ಶಾಂತವಾಗಿರಿ ಮತ್ತು ಬ್ಯಾಟರಿ ಉಳಿಸಿ.",
            "ta" to "அவசர SOS ஆஃப்லைனில் அனுப்பப்பட்டது. அமைதியாக இருந்து பேட்டரியை சேமிக்கவும்.",
            "te" to "అత్యవసర SOS ఆఫ్‌లైన్‌లో పంపబడింది. ప్రశాంతంగా ఉండండి మరియు బ్యాటరీ ఆదా చేయండి.",
            "ml" to "അടിയന്തര SOS ഓഫ്‌ലൈനായി അയച്ചു. ശാന്തരായിരിക്കുക, ബാറ്ററി ലാഭിക്കുക."
        ),
        "trapped_help" to mapOf(
            "en" to "I am trapped under debris/flood water and need immediate rescue.",
            "hi" to "मैं मलबे/बाढ़ के पानी में फंसा हूं और मुझे तुरंत बचाव की जरूरत है।",
            "kn" to "ನಾನು ಅವಶೇಷ/ಪ್ರವಾಹದ ನೀರಿನಲ್ಲಿ ಸಿಲುಕಿಕೊಂಡಿದ್ದೇನೆ, ತಕ್ಷಣ ರಕ್ಷಣೆ ಬೇಕಾಗಿದೆ.",
            "ta" to "நான் இடிபாடுகள்/வெள்ள நீரில் சிக்கியுள்ளேன், உடனடி மீட்பு தேவை.",
            "te" to "నేను శిథిలాలు/వరద నీటిలో చిక్కుకున్నాను, తక్షణ సహాయం కావాలి.",
            "ml" to "ഞാൻ അവശിഷ്ടങ്ങൾ/വെള്ളപ്പൊക്കത്തിൽ കുടുങ്ങിയിരിക്കുകയാണ്, അടിയന്തര രക്ഷാപ്രവർത്തനം ആവശ്യമാണ്."
        ),
        "medical_help" to mapOf(
            "en" to "Medical emergency: severe injury or bleeding. Need urgent first aid.",
            "hi" to "चिकित्सा आपातकाल: गंभीर चोट या रक्तस्राव। तुरंत प्राथमिक उपचार चाहिए।",
            "kn" to "ವೈದ್ಯಕೀಯ ತುರ್ತುಸ್ಥಿತಿ: ಗಂಭೀರ ಗಾಯ ಅಥವಾ ರಕ್ತಸ್ರಾವ. ತಕ್ಷಣ ಪ್ರಥಮ ಚಿಕಿತ್ಸೆ ಬೇಕು.",
            "ta" to "மருத்துவ அவசரம்: கடுமையான காயம் அல்லது இரத்தப்போக்கு. உடனடி முதலுதவி தேவை.",
            "te" to "వైద్య అత్యవసర పరిస్థితి: తీవ్రమైన గాయం లేదా రక్తస్రావం. తక్షణ ప్రథమ చికిత్స కావాలి.",
            "ml" to "മെഡിക്കൽ അടിയന്തരാവസ്ഥ: ഗുരുതരമായ പരിക്കോ രക്തസ്രാവമോ ഉണ്ട്. അടിയന്തര പ്രഥമശുശ്രൂഷ ആവശ്യമാണ്."
        ),
        "i_am_safe" to mapOf(
            "en" to "I am safe and accounted for at my current location.",
            "hi" to "मैं सुरक्षित हूं और अपने वर्तमान स्थान पर ठीक हूं।",
            "kn" to "ನಾನು ಸುರಕ್ಷಿತವಾಗಿದ್ದೇನೆ ಮತ್ತು ನನ್ನ ಪ್ರಸ್ತುತ ಸ್ಥಳದಲ್ಲಿ ಕ್ಷೇಮವಾಗಿದ್ದೇನೆ.",
            "ta" to "நான் பாதுகாப்பாக உள்ளேன் மற்றும் எனது தற்போதைய இடத்தில் நலமாக உள்ளேன்.",
            "te" to "నేను సురక్షితంగా ఉన్నాను మరియు నా ప్రస్తుత స్థానంలో క్షేమంగా ఉన్నాను.",
            "ml" to "ഞാൻ സുരക്ഷിതനാണ്, എന്റെ നിലവിലെ സ്ഥലത്ത് സുഖമായിരിക്കുന്നു."
        )
    )

    fun phrase(key: String, langCode: String): String {
        val code = langCode.lowercase(Locale.ROOT)
        return phrases[key]?.get(code) ?: phrases[key]?.get("en") ?: key
    }

    fun quickTemplates(langCode: String): List<EmergencyTemplate> = listOf(
        EmergencyTemplate(
            id = "tpl_trapped",
            title = "Trapped / Flood",
            body = phrase("trapped_help", langCode),
            category = EmergencyCategory.TRAPPED
        ),
        EmergencyTemplate(
            id = "tpl_medical",
            title = "Medical Trauma",
            body = phrase("medical_help", langCode),
            category = EmergencyCategory.MEDICAL
        ),
        EmergencyTemplate(
            id = "tpl_safe",
            title = "I Am Safe",
            body = phrase("i_am_safe", langCode),
            category = EmergencyCategory.OTHER
        )
    )
}
