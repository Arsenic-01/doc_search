package com.dsa.search.pyq;

import com.dsa.search.pyq.PyqModels.SyllabusTopic;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic hierarchical syllabus parser.
 * Strips college/administrative headers, splits Units/Modules, and extracts clean topics.
 */
public class SyllabusParser {

    private static final Pattern UNIT_HEADER_PATTERN = Pattern.compile(
        "^(?:unit|module|chapter|part)\\s*[-–:#.]?\\s*([ivxlcdm\\d]+)\\s*[:\\-–.]?\\s*(.*)$",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern HOURS_TAG_PATTERN = Pattern.compile(
        "\\[(?:\\d+\\s*(?:hrs?|hours?|l|lectures?)?)\\]|\\(\\s*\\d+\\s*(?:hrs?|hours?|lectures?)\\s*\\)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ADMIN_NOISE_PATTERN = Pattern.compile(
        "(?:in[is]{1,2}titute\\s*of\\s*(?:technology|engineering)|college\\s*of\\s*(?:engineering|technology)|"
            + "university|charitable\\s*trust|affiliated\\s*to|"
            + "autonomous\\s*in[is]{1,2}titute|issue\\s*\\d+|rev\\s*no|ff\\s*no|course\\s*code|"
            + "subject\\s*code|teaching\\s*scheme|examination\\s*scheme|credits?\\s*:|"
            + "prerequisites?|course\\s*objectives?|course\\s*outcomes?|text\\s*books?|"
            + "reference\\s*books?|academic\\s*year|semester\\s*:|branch\\s*:|"
            + "pin\\s*\\d{6}|pune\\s*[-–]?\\s*\\d{6}|page\\s+\\d+\\s+of\\s+\\d+|"
            + "end\\s+semester|in[-\\s]?semester|assessment\\s+scheme|co\\s*[-–]?\\s*po)",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern LEADING_BULLET_PATTERN = Pattern.compile(
        "^(?:[•\\-*]|\\d+(?:\\.\\d+)*[.)]?)\\s+"
    );

    public List<SyllabusTopic> parse(String syllabusText) {
        if (syllabusText == null || syllabusText.isBlank()) {
            return List.of();
        }

        List<SyllabusTopic> topics = new ArrayList<>();
        String currentUnit = "Core Syllabus";
        String[] lines = syllabusText.split("\\r?\\n");
        int topicCounter = 1;

        for (String rawLine : lines) {
            String trimmed = HOURS_TAG_PATTERN.matcher(rawLine.trim()).replaceAll("").trim();
            // Strip trailing CO/hours tags like "CO1", "(8L)", etc.
            trimmed = trimmed.replaceAll("\\s*\\bCO\\d+\\b\\s*$", "").trim();
            if (trimmed.isEmpty()) continue;

            if (ADMIN_NOISE_PATTERN.matcher(trimmed).find()) {
                continue;
            }

            Matcher unitMatcher = UNIT_HEADER_PATTERN.matcher(trimmed);
            if (unitMatcher.matches()) {
                String unitId = unitMatcher.group(1).toUpperCase();
                String unitTitle = unitMatcher.group(2) == null ? "" : unitMatcher.group(2).trim();
                if (unitTitle.isEmpty()) {
                    currentUnit = "Unit " + unitId;
                } else {
                    int colonIdx = unitTitle.indexOf(':');
                    if (colonIdx > 0 && colonIdx < unitTitle.length() - 1) {
                        currentUnit = "Unit " + unitId + ": " + unitTitle.substring(0, colonIdx).trim();
                        String inlineTopics = unitTitle.substring(colonIdx + 1).trim();
                        for (String part : splitRespectingParentheses(inlineTopics)) {
                            String clean = cleanTopicName(part);
                            if (isValidTopic(clean)) {
                                topics.add(new SyllabusTopic("T" + (topicCounter++), currentUnit, clean, rawLine));
                            }
                        }
                    } else {
                        currentUnit = "Unit " + unitId + ": " + unitTitle;
                    }
                }
                continue;
            }

            String withoutBullet = LEADING_BULLET_PATTERN.matcher(trimmed).replaceFirst("").trim();
            if (withoutBullet.isEmpty()) continue;

            // If line looks like "Topic Group: subtopic1, subtopic2", strip "Topics:" label if generic
            if (withoutBullet.toLowerCase().startsWith("topics:") || withoutBullet.toLowerCase().startsWith("contents:")) {
                withoutBullet = withoutBullet.substring(withoutBullet.indexOf(':') + 1).trim();
            }

            List<String> splitTopics = splitRespectingParentheses(withoutBullet);
            for (String segment : splitTopics) {
                String clean = cleanTopicName(segment);
                if (isValidTopic(clean)) {
                    topics.add(new SyllabusTopic("T" + (topicCounter++), currentUnit, clean, rawLine));
                }
            }
        }

        return topics;
    }

    private boolean isValidTopic(String clean) {
        if (clean == null || clean.length() < 3) return false;
        if (clean.matches("[\\d\\s.,:/\\-]+")) return false;
        return !ADMIN_NOISE_PATTERN.matcher(clean).find();
    }

    private List<String> splitRespectingParentheses(String text) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '(' || ch == '[') {
                depth++;
                current.append(ch);
            } else if (ch == ')' || ch == ']') {
                depth = Math.max(0, depth - 1);
                current.append(ch);
            } else if ((ch == ',' || ch == ';') && depth == 0) {
                String item = current.toString().trim();
                if (!item.isEmpty()) result.add(item);
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        String tail = current.toString().trim();
        if (!tail.isEmpty()) {
            result.add(tail);
        }
        return result;
    }

    private String cleanTopicName(String raw) {
        if (raw == null) return "";
        String cleaned = LEADING_BULLET_PATTERN.matcher(raw.trim()).replaceFirst("").trim();
        cleaned = cleaned.replaceAll("\\s+", " ");
        cleaned = cleaned.replaceAll("^[.:\\-–]+|[.:\\-–]+$", "").trim();
        return cleaned;
    }
}
