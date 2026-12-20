package com.resqnet.app.ai

import com.resqnet.app.domain.model.EmergencyCategory
import java.util.Locale

data class OfflineAiGuidance(
    val suggestedCategory: EmergencyCategory,
    val suggestedPriority: Int,
    val advice: String,
    val translatedSummary: String,
    val sourceLabel: String
)

/**
 * Guaranteed offline AI fallback providing verified first-aid & disaster checklists.
 * Never makes a medical diagnosis and never blocks offline SOS delivery.
 */
object OfflineAiEngine {

    fun classifyText(text: String): Pair<EmergencyCategory, Int> {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("trapped") || lower.contains("rubble") || lower.contains("collapse") || lower.contains("flood") ->
                EmergencyCategory.TRAPPED to 5
            lower.contains("fire") || lower.contains("smoke") || lower.contains("gas") || lower.contains("explosion") ->
                EmergencyCategory.FIRE to 5
            lower.contains("bleed") || lower.contains("unconscious") || lower.contains("breath") || lower.contains("fracture") || lower.contains("heart") ->
                EmergencyCategory.MEDICAL to 5
            lower.contains("accident") || lower.contains("crash") || lower.contains("collision") ->
                EmergencyCategory.ACCIDENT to 4
            lower.contains("danger") || lower.contains("attack") || lower.contains("threat") ->
                EmergencyCategory.SECURITY to 4
            lower.contains("water") || lower.contains("food") || lower.contains("insulin") || lower.contains("battery") ->
                EmergencyCategory.SUPPLIES to 3
            else -> EmergencyCategory.OTHER to 3
        }
    }

    fun analyzeOffline(text: String, targetLang: String = "en"): OfflineAiGuidance {
        val (cat, prio) = classifyText(text)
        val guidance = when (cat) {
            EmergencyCategory.TRAPPED ->
                "Verified Trapped Safety: Conserve device battery; tap pipes/walls in 3-burst intervals instead of continuous shouting; cover nose/mouth from dust; stay clear of damaged electrical lines."
            EmergencyCategory.FIRE ->
                "Verified Fire/Smoke Safety: Stay low near the floor beneath smoke; cover nose/mouth with a wet cloth; check doors with back of hand before opening; never use elevators."
            EmergencyCategory.MEDICAL ->
                "Verified First-Aid Checklist (not a diagnosis): Check scene safety; apply firm direct pressure with clean cloth on bleeding wounds; keep airway clear; do not move suspected spine injuries unless fire/collapse threatens."
            EmergencyCategory.ACCIDENT ->
                "Verified Accident Safety: Turn off ignition if safe; keep bystanders clear of traffic/fuel leaks; keep injured warm and still until responders arrive."
            EmergencyCategory.SECURITY ->
                "Verified Security Safety: Move to a secure interior room or verified safe zone, silence non-essential phone audio while keeping ResQNet beacon active."
            EmergencyCategory.SUPPLIES ->
                "Verified Survival Checklist: Ration clean drinking water, protect essential medicines (e.g., insulin) from heat, enable ResQNet battery-saver Disaster Mode."
            EmergencyCategory.OTHER ->
                "Verified Disaster Checklist: Send offline SOS immediately, move to higher ground/open safe space if structurally safe, and keep Bluetooth + Wi-Fi enabled for peer relay."
        }
        val translated = MultilingualEmergencyCatalog.phrase("sos_sent", targetLang)
        return OfflineAiGuidance(
            suggestedCategory = cat,
            suggestedPriority = prio,
            advice = guidance,
            translatedSummary = translated,
            sourceLabel = "Offline Verified Safety Knowledge Base"
        )
    }
}
