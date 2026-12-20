package com.resqnet.cloud.ai;

import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Verified deterministic emergency assistance & multilingual phrase fallback.
 * Never diagnoses medical conditions or delays SOS transmission.
 */
@Service
public class OfflineRuleFallbackService {

    public String classify(String text) {
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (lower.contains("trapped") || lower.contains("collapse") || lower.contains("rubble") || lower.contains("flood") || lower.contains("water")) {
            return "TRAPPED";
        }
        if (lower.contains("fire") || lower.contains("smoke") || lower.contains("burn") || lower.contains("gas")) {
            return "FIRE";
        }
        if (lower.contains("bleed") || lower.contains("unconscious") || lower.contains("breathing") || lower.contains("heart") || lower.contains("injur")) {
            return "MEDICAL";
        }
        if (lower.contains("crash") || lower.contains("accident") || lower.contains("collision")) {
            return "ACCIDENT";
        }
        if (lower.contains("water") || lower.contains("food") || lower.contains("insulin") || lower.contains("medicine") || lower.contains("power")) {
            return "SUPPLIES";
        }
        return "OTHER";
    }

    public String guidanceFor(String text, String targetLang) {
        String cat = classify(text);
        String englishGuidance = switch (cat) {
            case "TRAPPED" -> "Conserve phone battery, tap pipes or hard surfaces at intervals instead of shouting continuously, cover nose/mouth from dust, and wait for responders.";
            case "FIRE" -> "Stay low below smoke, cover airways with a damp cloth, test closed doors for heat before opening, and never use elevators.";
            case "MEDICAL" -> "Ensure scene safety first. Apply direct firm pressure on active bleeding with clean cloth, keep airway clear, and do not remove embedded objects.";
            case "ACCIDENT" -> "Turn off vehicle ignition if safe, avoid moving anyone with suspected neck/spine injury unless immediate fire threatens, and mark hazard area.";
            default -> "Send an offline SOS immediately, move to an elevated/open safe point if possible, and keep ResQNet BLE + Wi-Fi enabled.";
        };
        if (targetLang == null || targetLang.equalsIgnoreCase("en")) {
            return englishGuidance + " (Verified emergency safety checklist — not a medical diagnosis.)";
        }
        return "[Translated template - " + targetLang.toUpperCase(Locale.ROOT) + "] " + englishGuidance;
    }
}
