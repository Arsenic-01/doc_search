package com.dsa.search.pyq;

/**
 * Semantic document block classifications emitted by the hierarchical FSM segmenter.
 */
public enum DocumentBlockType {
    INSTITUTIONAL_METADATA,
    COURSE_CATALOG,
    SUBJECT_HEADER,
    TEACHING_SCHEME,
    EXAMINATION_SCHEME,
    PREREQUISITES,
    COURSE_OBJECTIVES,
    COURSE_OUTCOMES,
    THEORY_SECTION,
    UNIT_HEADER,
    TOPIC_CONTENT,
    PRACTICAL_LIST,
    PROJECT_LIST,
    TEXTBOOK_REFERENCES,
    OUTCOME_MAPPING_MATRIX,
    ADMINISTRATIVE_CONTENT,
    UNKNOWN;

    public boolean isTheoryContent() {
        return this == THEORY_SECTION || this == UNIT_HEADER || this == TOPIC_CONTENT;
    }
}
