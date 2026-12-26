package com.example.model

enum class WorkMode(val label: String, val shortHint: String, val temperature: Float) {
    OFFICE_OPS(
        label = "Office Ops",
        shortHint = "Tally • GST • Excel • Drafts",
        temperature = 0.2f
    ),
    GENERAL(
        label = "General",
        shortHint = "Summarize • Proofread • Research",
        temperature = 0.6f
    )
}

enum class AppLanguage(val code: String, val shortLabel: String, val instructionName: String) {
    HINGLISH("hinglish", "Hinglish", "natural Hinglish (Roman Hindi mixed with crisp English office terms)"),
    ENGLISH("en", "EN", "clear, crisp professional English"),
    HINDI("hi", "HI", "clear, natural Hindi (Devanagari script with standard accounting/Excel terms kept readable)")
}

enum class ArtifactType(val key: String, val displayLabel: String) {
    FORMULA("formula", "Formula"),
    TABLE("table", "Table"),
    TALLY_NOTE("tally_note", "Tally Note"),
    EMAIL_DRAFT("email_draft", "Email Draft"),
    CHECKLIST("checklist", "Checklist"),
    CODE("code", "Code / Script");

    companion object {
        fun fromKey(raw: String): ArtifactType = when (raw.lowercase().trim()) {
            "formula", "excel", "sheets" -> FORMULA
            "table", "data", "csv", "sheet" -> TABLE
            "tally_note", "tally", "gst", "voucher", "accounting" -> TALLY_NOTE
            "email_draft", "email", "draft", "letter" -> EMAIL_DRAFT
            "checklist", "todo", "steps" -> CHECKLIST
            "code", "script", "json", "sql" -> CODE
            else -> CODE
        }
    }
}

data class ArtifactItem(
    val id: String,
    val type: ArtifactType,
    val title: String,
    val language: String = "",
    val content: String = "",
    val tableHeaders: List<String> = emptyList(),
    val tableRows: List<List<String>> = emptyList(),
    val checklistItems: List<String> = emptyList()
)

data class StructuredAiResponse(
    val title: String,
    val summary: String,
    val reasoning: String = "",
    val showReasoningByDefault: Boolean = false,
    val followUpQuestion: String = "",
    val artifacts: List<ArtifactItem> = emptyList()
)

data class ChatMessageItem(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val role: String, // "user" or "model"
    val rawContent: String,
    val structured: StructuredAiResponse? = null,
    val attachmentNames: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class QuickActionCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val targetMode: WorkMode,
    val isFileAction: Boolean = false,
    val promptEn: String = "",
    val promptHi: String = "",
    val promptHinglish: String = ""
) {
    fun promptFor(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> promptEn
        AppLanguage.HINDI -> promptHi
        AppLanguage.HINGLISH -> promptHinglish
    }
}

val QuickStartDeck = listOf(
    QuickActionCard(
        id = "tally_gst",
        title = "Tally & GST",
        subtitle = "Voucher entries, HSN & ITC notes",
        targetMode = WorkMode.OFFICE_OPS,
        promptEn = "Give me step-by-step Tally Prime voucher entries for an interstate B2B purchase of goods worth ₹50,000 + 18% IGST from a registered vendor, with ITC claim notes.",
        promptHi = "एक रजिस्टर्ड वेंडर से ₹50,000 + 18% IGST की इंटरस्टेट B2B खरीद की Tally Prime में स्टेप-बाय-स्टेप वाउचर एंट्री और ITC नोट्स दें।",
        promptHinglish = "Registered vendor se ₹50,000 + 18% IGST ki interstate B2B purchase ki Tally Prime voucher entry step-by-step do, aur ITC claim ke rules bhi batao."
    ),
    QuickActionCard(
        id = "excel_formulas",
        title = "Excel Formulas",
        subtitle = "XLOOKUP, SUMIFS & cleanup",
        targetMode = WorkMode.OFFICE_OPS,
        promptEn = "Create an Excel & Google Sheets formula guide using XLOOKUP with fallback and SUMIFS to match GSTIN invoice totals between Sheet1 and Sheet2.",
        promptHi = "Sheet1 और Sheet2 के बीच GSTIN इनवॉइस टोटल मिलाने के लिए XLOOKUP और SUMIFS फ़ॉर्मूला गाइड बनाएं।",
        promptHinglish = "Sheet1 aur Sheet2 ke beech GSTIN ke basis par invoice total match karne ke liye XLOOKUP aur SUMIFS formula banao, error handling ke saath."
    ),
    QuickActionCard(
        id = "email_drafts",
        title = "Email Drafts",
        subtitle = "Polite payment follow-ups & replies",
        targetMode = WorkMode.OFFICE_OPS,
        promptEn = "Draft a polite yet firm payment reminder email for an overdue invoice (15 days past due) with placeholders for Invoice No, Amount, and Due Date.",
        promptHi = "15 दिन से बकाया इनवॉइस के लिए विनम्र लेकिन स्पष्ट पेमेंट रिमाइंडर ईमेल ड्राफ्ट करें (Invoice No, Amount और Due Date के प्लेसहोल्डर के साथ)।",
        promptHinglish = "15 days overdue invoice ke liye polite but firm payment reminder email draft karo. Invoice No, Amount aur Due Date ke placeholders rakhna."
    ),
    QuickActionCard(
        id = "analyze_file",
        title = "Analyze File",
        subtitle = "Upload Excel, CSV, PDF or photo",
        targetMode = WorkMode.OFFICE_OPS,
        isFileAction = true
    ),
    QuickActionCard(
        id = "summarize",
        title = "Summarize",
        subtitle = "Key points, risks & action items",
        targetMode = WorkMode.GENERAL,
        promptEn = "Summarize the following text into executive highlights, key numbers, open questions, and next action items:\n\n",
        promptHi = "नीचे दिए गए टेक्स्ट को मुख्य बिंदुओं, ज़रूरी नंबरों, सवालों और अगले एक्शन आइटम्स में संक्षिप्त करें:\n\n",
        promptHinglish = "Is text ko concise summary, key numbers, risks aur next action items mein tod kar batao:\n\n"
    ),
    QuickActionCard(
        id = "proofread",
        title = "Proofread",
        subtitle = "Fix grammar & sharpen tone",
        targetMode = WorkMode.GENERAL,
        promptEn = "Proofread this message for grammar, clarity, and polite professional tone. Also suggest a shorter one-line version:\n\n",
        promptHi = "इस संदेश की व्याकरण, स्पष्टता और प्रोफेशनल टोन सुधारें। साथ ही एक छोटा एक-लाइन वर्ज़न भी दें:\n\n",
        promptHinglish = "Is message ko grammar aur professional tone ke liye polish karo, aur ek crisp short version bhi do:\n\n"
    ),
    QuickActionCard(
        id = "checklist",
        title = "Checklist",
        subtitle = "Month-end close & SOP steps",
        targetMode = WorkMode.OFFICE_OPS,
        promptEn = "Create a practical GST & month-end office closing checklist covering GSTR-1, GSTR-2B reconciliation, TDS payments, bank BRS, and pending bills.",
        promptHi = "GSTR-1, GSTR-2B मिलान, TDS भुगतान, बैंक BRS और पेंडिंग बिलों के लिए मंथ-एंड क्लोज़िंग चेकलिस्ट बनाएं।",
        promptHinglish = "Month-end office closing checklist banao jisme GSTR-1, GSTR-2B recon, TDS payment, bank BRS aur pending vendor bills covered hon."
    )
)

val RotatingPlaceholders = mapOf(
    AppLanguage.HINGLISH to listOf(
        "GST invoice reconcile karne ke liye XLOOKUP formula banao...",
        "Tally Prime mein RCM purchase entry kaise karein?",
        "Client ke liye polite payment follow-up email draft karo...",
        "Excel/CSV file attach karo aur instant summary pucho..."
    ),
    AppLanguage.ENGLISH to listOf(
        "Write an XLOOKUP + SUMIFS formula to reconcile two sheets...",
        "Draft a polite overdue payment follow-up email...",
        "Explain Tally Prime voucher entry for RCM GST purchase...",
        "Attach a PDF, Excel, or receipt photo to analyze..."
    ),
    AppLanguage.HINDI to listOf(
        "दो शीट्स मिलाने के लिए XLOOKUP और SUMIFS फ़ॉर्मूला बनाएं...",
        "Tally Prime में RCM खरीद की एंट्री कैसे करें?",
        "ओवरड्यू इनवॉइस के लिए प्रोफेशनल रिमाइंडर ईमेल लिखें...",
        "PDF, Excel या रसीद फ़ोटो जोड़कर विश्लेषण करें..."
    )
)
