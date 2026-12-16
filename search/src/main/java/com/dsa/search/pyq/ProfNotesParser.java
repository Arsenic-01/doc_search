package com.dsa.search.pyq;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parses optional professor hints, syllabus modifications, and exclusions into
 * structured directives (EXCLUDE, MODIFIED, BOOST, STYLE_PREFERENCE).
 */
public class ProfNotesParser {

    public static class Directive {
        private final String rawLine;
        private final String type; // EXCLUDE, MODIFIED, BOOST, STYLE_PREFERENCE
        private final String targetConcept;
        private final String preferredStyle;

        public Directive(String rawLine, String type, String targetConcept, String preferredStyle) {
            this.rawLine = rawLine;
            this.type = type;
            this.targetConcept = targetConcept;
            this.preferredStyle = preferredStyle;
        }

        public String getRawLine() { return rawLine; }
        public String getType() { return type; }
        public String getTargetConcept() { return targetConcept; }
        public String getPreferredStyle() { return preferredStyle; }
    }

    private static final Pattern EXCLUDE_CUE = Pattern.compile(
        "\\b(skip|skipped|omit|omitted|remove|removed|delete|deleted|exclude|excluded|drop|dropped|not\\s+in\\s+syllabus|out\\s+of\\s+syllabus|won't\\s+come|wont\\s+come|no\\s+need|cancelled|canceled)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MODIFIED_CUE = Pattern.compile(
        "\\b(added|newly\\s+added|new\\s+topic|modified|updated|revised|replaced|changed|introduced|extra\\s+topic)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BOOST_CUE = Pattern.compile(
        "\\b(imp|important|very\\s+important|v\\.?imp|must\\s+do|must\\s+practice|focus|focused|stress|stressed|emphasized|sure\\s+shot|guaranteed|high\\s+weightage|prof\\s+said|sir\\s+said|maam\\s+said|mam\\s+said|priority)\\b",
        Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NOISE_PHRASES = Pattern.compile(
        "\\b(prof|professor|sir|mam|ma'am|maam|teacher|said|told|asked|to|focus|on|very|must|do|practice|this|that|unit|module|part|is|are|was|were|has|been|will|come|for|exam|marks|mark|only|also|please|check|cover|the|and)\\b",
        Pattern.CASE_INSENSITIVE
    );

    public List<Directive> parse(String profNotes) {
        if (profNotes == null || profNotes.isBlank()) {
            return List.of();
        }

        List<Directive> directives = new ArrayList<>();
        // Split on newlines, semicolons, or period+space boundaries
        String[] segments = profNotes.split("[\\r?\\n;]+|(?<=\\.)\\s+");

        for (String seg : segments) {
            String trimmed = seg.replaceAll("^[•\\-*\\d.)]+\\s*", "").trim();
            if (trimmed.length() < 3) continue;

            String type = "BOOST";
            if (EXCLUDE_CUE.matcher(trimmed).find()) {
                type = "EXCLUDE";
            } else if (MODIFIED_CUE.matcher(trimmed).find()) {
                type = "MODIFIED";
            } else if (BOOST_CUE.matcher(trimmed).find()) {
                type = "BOOST";
            }

            String preferredStyle = detectStylePreference(trimmed);

            String target = EXCLUDE_CUE.matcher(trimmed).replaceAll(" ");
            target = MODIFIED_CUE.matcher(target).replaceAll(" ");
            target = BOOST_CUE.matcher(target).replaceAll(" ");
            target = NOISE_PHRASES.matcher(target).replaceAll(" ");
            target = target.replaceAll("[:\\-–]+", " ").replaceAll("\\s+", " ").trim();

            if (target.isEmpty() && preferredStyle != null) {
                type = "STYLE_PREFERENCE";
                target = preferredStyle;
            } else if (target.isEmpty()) {
                target = trimmed;
            }

            directives.add(new Directive(trimmed, type, target, preferredStyle));
        }

        return directives;
    }

    private String detectStylePreference(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        if (lower.contains("numerical") || lower.contains("problem") || lower.contains("solve")) {
            return "NUMERICAL";
        }
        if (lower.contains("derivation") || lower.contains("derive") || lower.contains("proof")) {
            return "DERIVATION";
        }
        if (lower.contains("compare") || lower.contains("difference")) {
            return "COMPARISON";
        }
        return null;
    }
}
