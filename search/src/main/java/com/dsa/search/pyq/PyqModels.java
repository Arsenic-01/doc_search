package com.dsa.search.pyq;

import com.dsa.search.core.SearchResult;
import com.dsa.search.service.ExtractedPage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PyqModels {

    public static class PyqPaperInput {
        private String paperId;
        private String paperLabel;
        private Integer year;
        private String session;
        private String rawText;
        private List<ExtractedPage> pages;

        public PyqPaperInput() {}

        public PyqPaperInput(String paperLabel, Integer year, String rawText) {
            this.paperLabel = paperLabel;
            this.year = year;
            this.rawText = rawText;
        }

        public String getPaperId() { return paperId; }
        public void setPaperId(String paperId) { this.paperId = paperId; }
        public String getPaperLabel() { return paperLabel; }
        public void setPaperLabel(String paperLabel) { this.paperLabel = paperLabel; }
        public Integer getYear() { return year; }
        public void setYear(Integer year) { this.year = year; }
        public String getSession() { return session; }
        public void setSession(String session) { this.session = session; }
        public String getRawText() { return rawText; }
        public void setRawText(String rawText) { this.rawText = rawText; }
        public List<ExtractedPage> getPages() { return pages; }
        public void setPages(List<ExtractedPage> pages) { this.pages = pages; }
    }

    public static class AnalyzePyqRequest {
        private String subject;
        private String subjectCode;
        private String semester;
        private String branch;
        private String curriculumScheme;
        private String syllabusText;
        private List<ExtractedPage> syllabusPages;
        private String selectedSyllabusCandidateId;
        private String analysisScope; // THEORY (default), PRACTICAL, BOTH
        private List<String> allowedTextbookDocuments;
        private List<String> excludedQuestionIds;
        private Boolean useLlmAssist;
        private String llmProvider; // gemini | openai | ollama
        private String llmApiKey;
        private String llmModel;
        private String llmEndpoint;
        private List<PyqPaperInput> papers;
        private Map<String, String> paperOverrides; // paperId -> ACCEPT | REJECT
        private String profNotes;
        private Integer topK;

        public AnalyzePyqRequest() {}

        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getSubjectCode() { return subjectCode; }
        public void setSubjectCode(String subjectCode) { this.subjectCode = subjectCode; }
        public String getSemester() { return semester; }
        public void setSemester(String semester) { this.semester = semester; }
        public String getBranch() { return branch; }
        public void setBranch(String branch) { this.branch = branch; }
        public String getCurriculumScheme() { return curriculumScheme; }
        public void setCurriculumScheme(String curriculumScheme) { this.curriculumScheme = curriculumScheme; }
        public String getSyllabusText() { return syllabusText; }
        public void setSyllabusText(String syllabusText) { this.syllabusText = syllabusText; }
        public List<ExtractedPage> getSyllabusPages() { return syllabusPages; }
        public void setSyllabusPages(List<ExtractedPage> syllabusPages) { this.syllabusPages = syllabusPages; }
        public String getSelectedSyllabusCandidateId() { return selectedSyllabusCandidateId; }
        public void setSelectedSyllabusCandidateId(String selectedSyllabusCandidateId) {
            this.selectedSyllabusCandidateId = selectedSyllabusCandidateId;
        }
        public String getAnalysisScope() { return analysisScope; }
        public void setAnalysisScope(String analysisScope) { this.analysisScope = analysisScope; }
        public List<String> getAllowedTextbookDocuments() { return allowedTextbookDocuments; }
        public void setAllowedTextbookDocuments(List<String> allowedTextbookDocuments) {
            this.allowedTextbookDocuments = allowedTextbookDocuments;
        }
        public List<String> getExcludedQuestionIds() { return excludedQuestionIds; }
        public void setExcludedQuestionIds(List<String> excludedQuestionIds) {
            this.excludedQuestionIds = excludedQuestionIds;
        }
        public Boolean getUseLlmAssist() { return useLlmAssist; }
        public void setUseLlmAssist(Boolean useLlmAssist) { this.useLlmAssist = useLlmAssist; }
        public String getLlmProvider() { return llmProvider; }
        public void setLlmProvider(String llmProvider) { this.llmProvider = llmProvider; }
        public String getLlmApiKey() { return llmApiKey; }
        public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }
        public String getLlmModel() { return llmModel; }
        public void setLlmModel(String llmModel) { this.llmModel = llmModel; }
        public String getLlmEndpoint() { return llmEndpoint; }
        public void setLlmEndpoint(String llmEndpoint) { this.llmEndpoint = llmEndpoint; }
        public List<PyqPaperInput> getPapers() { return papers; }
        public void setPapers(List<PyqPaperInput> papers) { this.papers = papers; }
        public Map<String, String> getPaperOverrides() { return paperOverrides; }
        public void setPaperOverrides(Map<String, String> paperOverrides) { this.paperOverrides = paperOverrides; }
        public String getProfNotes() { return profNotes; }
        public void setProfNotes(String profNotes) { this.profNotes = profNotes; }
        public Integer getTopK() { return topK; }
        public void setTopK(Integer topK) { this.topK = topK; }
    }

    public static class SyllabusTopic {
        private String id;
        private String unitName;
        private String topicName;
        private String parentTopic;
        private List<String> subtopics = new ArrayList<>();
        private int sourcePage = 1;
        private String rawLine;
        private String profStatus; // NORMAL, BOOSTED, MODIFIED, EXCLUDED
        private String profReason;
        private int matchedQuestionCount;
        private int totalMarksSeen;
        private String coverageStatus; // HIGH_YIELD, COVERED, DUE_GAP, EXCLUDED
        private String gapReason;

        public SyllabusTopic(String id, String unitName, String topicName, String rawLine) {
            this.id = id;
            this.unitName = unitName;
            this.topicName = topicName;
            this.rawLine = rawLine;
            this.profStatus = "NORMAL";
            this.coverageStatus = "DUE_GAP";
        }

        public String getId() { return id; }
        public String getUnitName() { return unitName; }
        public String getTopicName() { return topicName; }
        public void setTopicName(String topicName) { this.topicName = topicName; }
        public String getParentTopic() { return parentTopic; }
        public void setParentTopic(String parentTopic) { this.parentTopic = parentTopic; }
        public List<String> getSubtopics() { return subtopics; }
        public void setSubtopics(List<String> subtopics) { this.subtopics = subtopics; }
        public int getSourcePage() { return sourcePage; }
        public void setSourcePage(int sourcePage) { this.sourcePage = sourcePage; }
        public String getRawLine() { return rawLine; }
        public String getProfStatus() { return profStatus; }
        public void setProfStatus(String profStatus) { this.profStatus = profStatus; }
        public String getProfReason() { return profReason; }
        public void setProfReason(String profReason) { this.profReason = profReason; }
        public int getMatchedQuestionCount() { return matchedQuestionCount; }
        public void setMatchedQuestionCount(int matchedQuestionCount) { this.matchedQuestionCount = matchedQuestionCount; }
        public int getTotalMarksSeen() { return totalMarksSeen; }
        public void setTotalMarksSeen(int totalMarksSeen) { this.totalMarksSeen = totalMarksSeen; }
        public String getCoverageStatus() { return coverageStatus; }
        public void setCoverageStatus(String coverageStatus) { this.coverageStatus = coverageStatus; }
        public String getGapReason() { return gapReason; }
        public void setGapReason(String gapReason) { this.gapReason = gapReason; }
    }

    public static class ParsedQuestion {
        private String id;
        private String paperId;
        private String paperLabel;
        private String sourceDocument;
        private int pageNumber;
        private int year;
        private String session;
        private String subjectName;
        private String subjectCode;
        private String questionNumber;
        private int marks;
        private String rawText;
        private String cleanStem;
        private boolean orOption;
        private String orGroupId;
        private String questionType;
        private String questionIntent;
        private double extractionConfidence;

        public ParsedQuestion(
            String id,
            String paperLabel,
            int year,
            String questionNumber,
            int marks,
            String rawText,
            String cleanStem,
            boolean orOption,
            String questionType
        ) {
            this.id = id;
            this.paperLabel = paperLabel;
            this.sourceDocument = paperLabel;
            this.pageNumber = 1;
            this.year = year;
            this.session = "Regular";
            this.questionNumber = questionNumber;
            this.marks = marks;
            this.rawText = rawText;
            this.cleanStem = cleanStem;
            this.orOption = orOption;
            this.questionType = questionType;
            this.questionIntent = questionType;
            this.extractionConfidence = 0.85;
        }

        public String getId() { return id; }
        public String getPaperId() { return paperId; }
        public void setPaperId(String paperId) { this.paperId = paperId; }
        public String getPaperLabel() { return paperLabel; }
        public String getSourceDocument() { return sourceDocument; }
        public void setSourceDocument(String sourceDocument) { this.sourceDocument = sourceDocument; }
        public int getPageNumber() { return pageNumber; }
        public void setPageNumber(int pageNumber) { this.pageNumber = pageNumber; }
        public int getYear() { return year; }
        public String getSession() { return session; }
        public void setSession(String session) { this.session = session; }
        public String getSubjectName() { return subjectName; }
        public void setSubjectName(String subjectName) { this.subjectName = subjectName; }
        public String getSubjectCode() { return subjectCode; }
        public void setSubjectCode(String subjectCode) { this.subjectCode = subjectCode; }
        public String getQuestionNumber() { return questionNumber; }
        public int getMarks() { return marks; }
        public String getRawText() { return rawText; }
        public String getCleanStem() { return cleanStem; }
        public boolean isOrOption() { return orOption; }
        public String getOrGroupId() { return orGroupId; }
        public void setOrGroupId(String orGroupId) { this.orGroupId = orGroupId; }
        public String getQuestionType() { return questionType; }
        public String getQuestionIntent() { return questionIntent; }
        public void setQuestionIntent(String questionIntent) { this.questionIntent = questionIntent; }
        public double getExtractionConfidence() { return extractionConfidence; }
        public void setExtractionConfidence(double extractionConfidence) {
            this.extractionConfidence = extractionConfidence;
        }
    }

    public static class ScoreBreakdown {
        private final double repeatScore;
        private final double marksScore;
        private final double recencyScore;
        private final double syllabusScore;
        private final double cohesionScore;
        private final double profBoostScore;

        public ScoreBreakdown(
            double repeatScore,
            double marksScore,
            double recencyScore,
            double syllabusScore,
            double cohesionScore,
            double profBoostScore
        ) {
            this.repeatScore = repeatScore;
            this.marksScore = marksScore;
            this.recencyScore = recencyScore;
            this.syllabusScore = syllabusScore;
            this.cohesionScore = cohesionScore;
            this.profBoostScore = profBoostScore;
        }

        public double getRepeatScore() { return repeatScore; }
        public double getMarksScore() { return marksScore; }
        public double getRecencyScore() { return recencyScore; }
        public double getSyllabusScore() { return syllabusScore; }
        public double getCohesionScore() { return cohesionScore; }
        public double getProfBoostScore() { return profBoostScore; }
    }

    public static class QuestionCluster {
        private String clusterId;
        private int rank;
        private String canonicalQuestion;
        private String questionType;
        private String questionIntent;
        private String priorityTier; // MUST_PRACTICE, HIGH_YIELD, TRENDING, PROF_FOCUS, SYLLABUS_GAP, EXCLUDED
        private double priorityScore;
        private int repeatCount; // Unique examination frequency
        private int rawOccurrenceCount;
        private List<Integer> distinctYears;
        private List<String> distinctSessions = new ArrayList<>();
        private double averageMarks;
        private int totalMarks;
        private String matchedUnit;
        private String matchedTopic;
        private List<String> secondaryTopics = new ArrayList<>();
        private double syllabusConfidence;
        private String alignmentStatus; // CONFIRMED_IN_SYLLABUS, PROBABLY_IN_SYLLABUS, AMBIGUOUS, OUTSIDE_SYLLABUS, EXCLUDED_BY_PROF, NEWLY_MODIFIED
        private String alignmentExplanation;
        private double clusterCohesion;
        private double averageExtractionConfidence;
        private boolean syntheticPrompt;
        private boolean profAdjusted;
        private String profAdjustmentNote;
        private String recommendationReason;
        private List<ParsedQuestion> variations;
        private ScoreBreakdown scoreBreakdown;
        private List<SearchResult> textbookReferences;

        public String getClusterId() { return clusterId; }
        public void setClusterId(String clusterId) { this.clusterId = clusterId; }
        public int getRank() { return rank; }
        public void setRank(int rank) { this.rank = rank; }
        public String getCanonicalQuestion() { return canonicalQuestion; }
        public void setCanonicalQuestion(String canonicalQuestion) { this.canonicalQuestion = canonicalQuestion; }
        public String getQuestionType() { return questionType; }
        public void setQuestionType(String questionType) { this.questionType = questionType; }
        public String getQuestionIntent() { return questionIntent; }
        public void setQuestionIntent(String questionIntent) { this.questionIntent = questionIntent; }
        public String getPriorityTier() { return priorityTier; }
        public void setPriorityTier(String priorityTier) { this.priorityTier = priorityTier; }
        public double getPriorityScore() { return priorityScore; }
        public void setPriorityScore(double priorityScore) { this.priorityScore = priorityScore; }
        public int getRepeatCount() { return repeatCount; }
        public void setRepeatCount(int repeatCount) { this.repeatCount = repeatCount; }
        public int getRawOccurrenceCount() { return rawOccurrenceCount; }
        public void setRawOccurrenceCount(int rawOccurrenceCount) { this.rawOccurrenceCount = rawOccurrenceCount; }
        public List<Integer> getDistinctYears() { return distinctYears; }
        public void setDistinctYears(List<Integer> distinctYears) { this.distinctYears = distinctYears; }
        public List<String> getDistinctSessions() { return distinctSessions; }
        public void setDistinctSessions(List<String> distinctSessions) { this.distinctSessions = distinctSessions; }
        public double getAverageMarks() { return averageMarks; }
        public void setAverageMarks(double averageMarks) { this.averageMarks = averageMarks; }
        public int getTotalMarks() { return totalMarks; }
        public void setTotalMarks(int totalMarks) { this.totalMarks = totalMarks; }
        public String getMatchedUnit() { return matchedUnit; }
        public void setMatchedUnit(String matchedUnit) { this.matchedUnit = matchedUnit; }
        public String getMatchedTopic() { return matchedTopic; }
        public void setMatchedTopic(String matchedTopic) { this.matchedTopic = matchedTopic; }
        public List<String> getSecondaryTopics() { return secondaryTopics; }
        public void setSecondaryTopics(List<String> secondaryTopics) { this.secondaryTopics = secondaryTopics; }
        public double getSyllabusConfidence() { return syllabusConfidence; }
        public void setSyllabusConfidence(double syllabusConfidence) { this.syllabusConfidence = syllabusConfidence; }
        public String getAlignmentStatus() { return alignmentStatus; }
        public void setAlignmentStatus(String alignmentStatus) { this.alignmentStatus = alignmentStatus; }
        public String getAlignmentExplanation() { return alignmentExplanation; }
        public void setAlignmentExplanation(String alignmentExplanation) { this.alignmentExplanation = alignmentExplanation; }
        public double getClusterCohesion() { return clusterCohesion; }
        public void setClusterCohesion(double clusterCohesion) { this.clusterCohesion = clusterCohesion; }
        public double getAverageExtractionConfidence() { return averageExtractionConfidence; }
        public void setAverageExtractionConfidence(double averageExtractionConfidence) {
            this.averageExtractionConfidence = averageExtractionConfidence;
        }
        public boolean isSyntheticPrompt() { return syntheticPrompt; }
        public void setSyntheticPrompt(boolean syntheticPrompt) { this.syntheticPrompt = syntheticPrompt; }
        public boolean isProfAdjusted() { return profAdjusted; }
        public void setProfAdjusted(boolean profAdjusted) { this.profAdjusted = profAdjusted; }
        public String getProfAdjustmentNote() { return profAdjustmentNote; }
        public void setProfAdjustmentNote(String profAdjustmentNote) { this.profAdjustmentNote = profAdjustmentNote; }
        public String getRecommendationReason() { return recommendationReason; }
        public void setRecommendationReason(String recommendationReason) { this.recommendationReason = recommendationReason; }
        public List<ParsedQuestion> getVariations() { return variations; }
        public void setVariations(List<ParsedQuestion> variations) { this.variations = variations; }
        public ScoreBreakdown getScoreBreakdown() { return scoreBreakdown; }
        public void setScoreBreakdown(ScoreBreakdown scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
        public List<SearchResult> getTextbookReferences() { return textbookReferences; }
        public void setTextbookReferences(List<SearchResult> textbookReferences) { this.textbookReferences = textbookReferences; }
    }

    public static class UnitAnalysis {
        private String unitName;
        private int topicCount;
        private int coveredTopicCount;
        private int questionCount;
        private int totalMarks;
        private double weightagePercent;
        private String likelihoodBand; // HIGH_LIKELIHOOD, MODERATE_LIKELIHOOD, SINGLE_PAPER_BASELINE, LOW_EVIDENCE
        private List<SyllabusTopic> topics;

        public UnitAnalysis(
            String unitName,
            int topicCount,
            int coveredTopicCount,
            int questionCount,
            int totalMarks,
            double weightagePercent,
            List<SyllabusTopic> topics
        ) {
            this(unitName, topicCount, coveredTopicCount, questionCount, totalMarks, weightagePercent, "LOW_EVIDENCE", topics);
        }

        public UnitAnalysis(
            String unitName,
            int topicCount,
            int coveredTopicCount,
            int questionCount,
            int totalMarks,
            double weightagePercent,
            String likelihoodBand,
            List<SyllabusTopic> topics
        ) {
            this.unitName = unitName;
            this.topicCount = topicCount;
            this.coveredTopicCount = coveredTopicCount;
            this.questionCount = questionCount;
            this.totalMarks = totalMarks;
            this.weightagePercent = weightagePercent;
            this.likelihoodBand = likelihoodBand;
            this.topics = topics;
        }

        public String getUnitName() { return unitName; }
        public int getTopicCount() { return topicCount; }
        public int getCoveredTopicCount() { return coveredTopicCount; }
        public int getQuestionCount() { return questionCount; }
        public int getTotalMarks() { return totalMarks; }
        public double getWeightagePercent() { return weightagePercent; }
        public String getLikelihoodBand() { return likelihoodBand; }
        public List<SyllabusTopic> getTopics() { return topics; }
    }

    public static class ProfDirectiveSummary {
        private String rawLine;
        private String directiveType; // BOOST, EXCLUDE, MODIFIED, STYLE_PREFERENCE
        private String targetConcept;
        private List<String> matchedTopics;
        private int affectedQuestionCount;

        public ProfDirectiveSummary(
            String rawLine,
            String directiveType,
            String targetConcept,
            List<String> matchedTopics,
            int affectedQuestionCount
        ) {
            this.rawLine = rawLine;
            this.directiveType = directiveType;
            this.targetConcept = targetConcept;
            this.matchedTopics = matchedTopics;
            this.affectedQuestionCount = affectedQuestionCount;
        }

        public String getRawLine() { return rawLine; }
        public String getDirectiveType() { return directiveType; }
        public String getTargetConcept() { return targetConcept; }
        public List<String> getMatchedTopics() { return matchedTopics; }
        public int getAffectedQuestionCount() { return affectedQuestionCount; }
    }

    public static class CatalogSubjectDto {
        private final String catalogId;
        private final String subjectCode;
        private final String subjectName;
        private final String semesterOrModule;
        private final List<String> aliases;
        private final int fullStartPage;
        private final int fullEndPage;
        private final int theoryStartPage;
        private final int theoryEndPage;
        private final int catalogPage;
        private final boolean detailedSyllabusAvailable;
        private final int unitCount;
        private final int practicalCount;
        private final double confidence;

        public CatalogSubjectDto(
            String catalogId,
            String subjectCode,
            String subjectName,
            String semesterOrModule,
            List<String> aliases,
            int fullStartPage,
            int fullEndPage,
            int theoryStartPage,
            int theoryEndPage,
            int catalogPage,
            boolean detailedSyllabusAvailable,
            int unitCount,
            int practicalCount,
            double confidence
        ) {
            this.catalogId = catalogId;
            this.subjectCode = subjectCode;
            this.subjectName = subjectName;
            this.semesterOrModule = semesterOrModule;
            this.aliases = aliases == null ? List.of() : aliases;
            this.fullStartPage = fullStartPage;
            this.fullEndPage = fullEndPage;
            this.theoryStartPage = theoryStartPage;
            this.theoryEndPage = theoryEndPage;
            this.catalogPage = catalogPage;
            this.detailedSyllabusAvailable = detailedSyllabusAvailable;
            this.unitCount = unitCount;
            this.practicalCount = practicalCount;
            this.confidence = confidence;
        }

        public String getCatalogId() { return catalogId; }
        public String getSubjectCode() { return subjectCode; }
        public String getSubjectName() { return subjectName; }
        public String getSemesterOrModule() { return semesterOrModule; }
        public List<String> getAliases() { return aliases; }
        public int getFullStartPage() { return fullStartPage; }
        public int getFullEndPage() { return fullEndPage; }
        public int getTheoryStartPage() { return theoryStartPage; }
        public int getTheoryEndPage() { return theoryEndPage; }
        public int getCatalogPage() { return catalogPage; }
        public boolean isDetailedSyllabusAvailable() { return detailedSyllabusAvailable; }
        public int getUnitCount() { return unitCount; }
        public int getPracticalCount() { return practicalCount; }
        public double getConfidence() { return confidence; }
    }

    public static class DiscoverSubjectsRequest {
        private String syllabusText;
        private List<ExtractedPage> syllabusPages;

        public String getSyllabusText() { return syllabusText; }
        public void setSyllabusText(String syllabusText) { this.syllabusText = syllabusText; }
        public List<ExtractedPage> getSyllabusPages() { return syllabusPages; }
        public void setSyllabusPages(List<ExtractedPage> syllabusPages) { this.syllabusPages = syllabusPages; }
    }

    public static class DiscoverSubjectsResponse {
        private final int pageCount;
        private final int subjectCount;
        private final int detailedSubjectCount;
        private final List<CatalogSubjectDto> subjects;
        private final List<String> warnings;

        public DiscoverSubjectsResponse(
            int pageCount,
            int subjectCount,
            int detailedSubjectCount,
            List<CatalogSubjectDto> subjects,
            List<String> warnings
        ) {
            this.pageCount = pageCount;
            this.subjectCount = subjectCount;
            this.detailedSubjectCount = detailedSubjectCount;
            this.subjects = subjects == null ? List.of() : subjects;
            this.warnings = warnings == null ? List.of() : warnings;
        }

        public int getPageCount() { return pageCount; }
        public int getSubjectCount() { return subjectCount; }
        public int getDetailedSubjectCount() { return detailedSubjectCount; }
        public List<CatalogSubjectDto> getSubjects() { return subjects; }
        public List<String> getWarnings() { return warnings; }
    }

    public static class SubjectCandidateDto {
        private final String candidateId;
        private final String subjectCode;
        private final String subjectName;
        private final int startPage;
        private final int endPage;
        private final int theoryStartPage;
        private final int theoryEndPage;
        private final boolean detailedSyllabusAvailable;
        private final double matchScore;
        private final String matchReason;

        public SubjectCandidateDto(
            String candidateId,
            String subjectCode,
            String subjectName,
            int startPage,
            int endPage,
            double matchScore,
            String matchReason
        ) {
            this(candidateId, subjectCode, subjectName, startPage, endPage, 0, 0, true, matchScore, matchReason);
        }

        public SubjectCandidateDto(
            String candidateId,
            String subjectCode,
            String subjectName,
            int startPage,
            int endPage,
            int theoryStartPage,
            int theoryEndPage,
            boolean detailedSyllabusAvailable,
            double matchScore,
            String matchReason
        ) {
            this.candidateId = candidateId;
            this.subjectCode = subjectCode;
            this.subjectName = subjectName;
            this.startPage = startPage;
            this.endPage = endPage;
            this.theoryStartPage = theoryStartPage;
            this.theoryEndPage = theoryEndPage;
            this.detailedSyllabusAvailable = detailedSyllabusAvailable;
            this.matchScore = matchScore;
            this.matchReason = matchReason;
        }

        public String getCandidateId() { return candidateId; }
        public String getSubjectCode() { return subjectCode; }
        public String getSubjectName() { return subjectName; }
        public int getStartPage() { return startPage; }
        public int getEndPage() { return endPage; }
        public int getTheoryStartPage() { return theoryStartPage; }
        public int getTheoryEndPage() { return theoryEndPage; }
        public boolean isDetailedSyllabusAvailable() { return detailedSyllabusAvailable; }
        public double getMatchScore() { return matchScore; }
        public String getMatchReason() { return matchReason; }
    }

    public static class PaperProcessingSummary {
        private final String paperId;
        private final String paperLabel;
        private final String sourceDocument;
        private final String detectedSubjectName;
        private final String detectedSubjectCode;
        private final Integer year;
        private final String session;
        private final int pageStart;
        private final int pageEnd;
        private final String status; // ACCEPTED, REJECTED_UNRELATED, AMBIGUOUS, DUPLICATE_REMOVED
        private final String reason;
        private final int extractedQuestionCount;
        private final String duplicateOf;

        public PaperProcessingSummary(
            String paperId,
            String paperLabel,
            String sourceDocument,
            String detectedSubjectName,
            String detectedSubjectCode,
            Integer year,
            String session,
            int pageStart,
            int pageEnd,
            String status,
            String reason,
            int extractedQuestionCount,
            String duplicateOf
        ) {
            this.paperId = paperId;
            this.paperLabel = paperLabel;
            this.sourceDocument = sourceDocument;
            this.detectedSubjectName = detectedSubjectName;
            this.detectedSubjectCode = detectedSubjectCode;
            this.year = year;
            this.session = session;
            this.pageStart = pageStart;
            this.pageEnd = pageEnd;
            this.status = status;
            this.reason = reason;
            this.extractedQuestionCount = extractedQuestionCount;
            this.duplicateOf = duplicateOf;
        }

        public String getPaperId() { return paperId; }
        public String getPaperLabel() { return paperLabel; }
        public String getSourceDocument() { return sourceDocument; }
        public String getDetectedSubjectName() { return detectedSubjectName; }
        public String getDetectedSubjectCode() { return detectedSubjectCode; }
        public Integer getYear() { return year; }
        public String getSession() { return session; }
        public int getPageStart() { return pageStart; }
        public int getPageEnd() { return pageEnd; }
        public String getStatus() { return status; }
        public String getReason() { return reason; }
        public int getExtractedQuestionCount() { return extractedQuestionCount; }
        public String getDuplicateOf() { return duplicateOf; }
    }

    public static class AnalysisPreview {
        private final String detectedSubjectName;
        private final String detectedSubjectCode;
        private final String selectedSyllabusRange;
        private final String theorySyllabusRange;
        private final String analysisScope;
        private final boolean subjectUnavailable;
        private final boolean multiSubjectSyllabus;
        private final boolean requiresSubjectConfirmation;
        private final List<SubjectCandidateDto> subjectCandidates;
        private final List<CatalogSubjectDto> discoveredSubjects;
        private final List<String> extractedSyllabusUnits;
        private final int syllabusTopicsCount;
        private final List<PaperProcessingSummary> paperSummaries;
        private final int acceptedPapersCount;
        private final int rejectedPapersCount;
        private final int ambiguousPapersCount;
        private final int duplicatePapersRemoved;
        private final int noiseLinesRemoved;
        private final int totalQuestionsExtracted;
        private final int lowConfidenceQuestionCount;
        private final List<ParsedQuestion> extractedQuestions;
        private final List<String> indexedDocuments;
        private final List<String> warnings;

        public AnalysisPreview(
            String detectedSubjectName,
            String detectedSubjectCode,
            String selectedSyllabusRange,
            boolean multiSubjectSyllabus,
            boolean requiresSubjectConfirmation,
            List<SubjectCandidateDto> subjectCandidates,
            List<String> extractedSyllabusUnits,
            int syllabusTopicsCount,
            List<PaperProcessingSummary> paperSummaries,
            int acceptedPapersCount,
            int rejectedPapersCount,
            int ambiguousPapersCount,
            int duplicatePapersRemoved,
            int noiseLinesRemoved,
            int totalQuestionsExtracted,
            int lowConfidenceQuestionCount,
            List<String> warnings
        ) {
            this(
                detectedSubjectName, detectedSubjectCode, selectedSyllabusRange, null, "THEORY", false,
                multiSubjectSyllabus, requiresSubjectConfirmation, subjectCandidates, List.of(),
                extractedSyllabusUnits, syllabusTopicsCount, paperSummaries, acceptedPapersCount,
                rejectedPapersCount, ambiguousPapersCount, duplicatePapersRemoved, noiseLinesRemoved,
                totalQuestionsExtracted, lowConfidenceQuestionCount, List.of(), List.of(), warnings
            );
        }

        public AnalysisPreview(
            String detectedSubjectName,
            String detectedSubjectCode,
            String selectedSyllabusRange,
            String theorySyllabusRange,
            String analysisScope,
            boolean subjectUnavailable,
            boolean multiSubjectSyllabus,
            boolean requiresSubjectConfirmation,
            List<SubjectCandidateDto> subjectCandidates,
            List<CatalogSubjectDto> discoveredSubjects,
            List<String> extractedSyllabusUnits,
            int syllabusTopicsCount,
            List<PaperProcessingSummary> paperSummaries,
            int acceptedPapersCount,
            int rejectedPapersCount,
            int ambiguousPapersCount,
            int duplicatePapersRemoved,
            int noiseLinesRemoved,
            int totalQuestionsExtracted,
            int lowConfidenceQuestionCount,
            List<ParsedQuestion> extractedQuestions,
            List<String> indexedDocuments,
            List<String> warnings
        ) {
            this.detectedSubjectName = detectedSubjectName;
            this.detectedSubjectCode = detectedSubjectCode;
            this.selectedSyllabusRange = selectedSyllabusRange;
            this.theorySyllabusRange = theorySyllabusRange;
            this.analysisScope = analysisScope;
            this.subjectUnavailable = subjectUnavailable;
            this.multiSubjectSyllabus = multiSubjectSyllabus;
            this.requiresSubjectConfirmation = requiresSubjectConfirmation;
            this.subjectCandidates = subjectCandidates;
            this.discoveredSubjects = discoveredSubjects == null ? List.of() : discoveredSubjects;
            this.extractedSyllabusUnits = extractedSyllabusUnits;
            this.syllabusTopicsCount = syllabusTopicsCount;
            this.paperSummaries = paperSummaries;
            this.acceptedPapersCount = acceptedPapersCount;
            this.rejectedPapersCount = rejectedPapersCount;
            this.ambiguousPapersCount = ambiguousPapersCount;
            this.duplicatePapersRemoved = duplicatePapersRemoved;
            this.noiseLinesRemoved = noiseLinesRemoved;
            this.totalQuestionsExtracted = totalQuestionsExtracted;
            this.lowConfidenceQuestionCount = lowConfidenceQuestionCount;
            this.extractedQuestions = extractedQuestions == null ? List.of() : extractedQuestions;
            this.indexedDocuments = indexedDocuments == null ? List.of() : indexedDocuments;
            this.warnings = warnings;
        }

        public String getDetectedSubjectName() { return detectedSubjectName; }
        public String getDetectedSubjectCode() { return detectedSubjectCode; }
        public String getSelectedSyllabusRange() { return selectedSyllabusRange; }
        public String getTheorySyllabusRange() { return theorySyllabusRange; }
        public String getAnalysisScope() { return analysisScope; }
        public boolean isSubjectUnavailable() { return subjectUnavailable; }
        public boolean isMultiSubjectSyllabus() { return multiSubjectSyllabus; }
        public boolean isRequiresSubjectConfirmation() { return requiresSubjectConfirmation; }
        public List<SubjectCandidateDto> getSubjectCandidates() { return subjectCandidates; }
        public List<CatalogSubjectDto> getDiscoveredSubjects() { return discoveredSubjects; }
        public List<String> getExtractedSyllabusUnits() { return extractedSyllabusUnits; }
        public int getSyllabusTopicsCount() { return syllabusTopicsCount; }
        public List<PaperProcessingSummary> getPaperSummaries() { return paperSummaries; }
        public int getAcceptedPapersCount() { return acceptedPapersCount; }
        public int getRejectedPapersCount() { return rejectedPapersCount; }
        public int getAmbiguousPapersCount() { return ambiguousPapersCount; }
        public int getDuplicatePapersRemoved() { return duplicatePapersRemoved; }
        public int getNoiseLinesRemoved() { return noiseLinesRemoved; }
        public int getTotalQuestionsExtracted() { return totalQuestionsExtracted; }
        public int getLowConfidenceQuestionCount() { return lowConfidenceQuestionCount; }
        public List<ParsedQuestion> getExtractedQuestions() { return extractedQuestions; }
        public List<String> getIndexedDocuments() { return indexedDocuments; }
        public List<String> getWarnings() { return warnings; }
    }

    public static class PyqDsaTelemetry {
        private int totalPapers;
        private int totalParsedQuestions;
        private int totalSyllabusTopics;
        private int clusterCount;
        private int dsuUnionOperations;
        private int dsuCohesionRejections;
        private int similarityEdges;
        private int tfidfVocabularySize;
        private int trieNodeCount;
        private long analysisTimeMs;

        public PyqDsaTelemetry(
            int totalPapers,
            int totalParsedQuestions,
            int totalSyllabusTopics,
            int clusterCount,
            int dsuUnionOperations,
            int dsuCohesionRejections,
            int similarityEdges,
            int tfidfVocabularySize,
            int trieNodeCount,
            long analysisTimeMs
        ) {
            this.totalPapers = totalPapers;
            this.totalParsedQuestions = totalParsedQuestions;
            this.totalSyllabusTopics = totalSyllabusTopics;
            this.clusterCount = clusterCount;
            this.dsuUnionOperations = dsuUnionOperations;
            this.dsuCohesionRejections = dsuCohesionRejections;
            this.similarityEdges = similarityEdges;
            this.tfidfVocabularySize = tfidfVocabularySize;
            this.trieNodeCount = trieNodeCount;
            this.analysisTimeMs = analysisTimeMs;
        }

        public int getTotalPapers() { return totalPapers; }
        public int getTotalParsedQuestions() { return totalParsedQuestions; }
        public int getTotalSyllabusTopics() { return totalSyllabusTopics; }
        public int getClusterCount() { return clusterCount; }
        public int getDsuUnionOperations() { return dsuUnionOperations; }
        public int getDsuCohesionRejections() { return dsuCohesionRejections; }
        public int getSimilarityEdges() { return similarityEdges; }
        public int getTfidfVocabularySize() { return tfidfVocabularySize; }
        public int getTrieNodeCount() { return trieNodeCount; }
        public long getAnalysisTimeMs() { return analysisTimeMs; }
    }

    public static class AnalyzePyqResponse {
        private String subject;
        private String subjectCode;
        private double syllabusCoveragePercent;
        private int mustPracticeCount;
        private AnalysisPreview preview;
        private List<QuestionCluster> recommendedQuestions;
        private List<QuestionCluster> gapPracticePrompts;
        private List<QuestionCluster> excludedQuestions;
        private List<UnitAnalysis> unitBreakdown;
        private List<ProfDirectiveSummary> profDirectives;
        private List<String> discoveredAcronyms = new ArrayList<>();
        private boolean llmAssistUsed;
        private String llmSummary;
        private PyqDsaTelemetry dsaTelemetry;

        public String getSubject() { return subject; }
        public void setSubject(String subject) { this.subject = subject; }
        public String getSubjectCode() { return subjectCode; }
        public void setSubjectCode(String subjectCode) { this.subjectCode = subjectCode; }
        public double getSyllabusCoveragePercent() { return syllabusCoveragePercent; }
        public void setSyllabusCoveragePercent(double syllabusCoveragePercent) { this.syllabusCoveragePercent = syllabusCoveragePercent; }
        public int getMustPracticeCount() { return mustPracticeCount; }
        public void setMustPracticeCount(int mustPracticeCount) { this.mustPracticeCount = mustPracticeCount; }
        public AnalysisPreview getPreview() { return preview; }
        public void setPreview(AnalysisPreview preview) { this.preview = preview; }
        public List<QuestionCluster> getRecommendedQuestions() { return recommendedQuestions; }
        public void setRecommendedQuestions(List<QuestionCluster> recommendedQuestions) { this.recommendedQuestions = recommendedQuestions; }
        public List<QuestionCluster> getGapPracticePrompts() { return gapPracticePrompts; }
        public void setGapPracticePrompts(List<QuestionCluster> gapPracticePrompts) { this.gapPracticePrompts = gapPracticePrompts; }
        public List<QuestionCluster> getExcludedQuestions() { return excludedQuestions; }
        public void setExcludedQuestions(List<QuestionCluster> excludedQuestions) { this.excludedQuestions = excludedQuestions; }
        public List<UnitAnalysis> getUnitBreakdown() { return unitBreakdown; }
        public void setUnitBreakdown(List<UnitAnalysis> unitBreakdown) { this.unitBreakdown = unitBreakdown; }
        public List<ProfDirectiveSummary> getProfDirectives() { return profDirectives; }
        public void setProfDirectives(List<ProfDirectiveSummary> profDirectives) { this.profDirectives = profDirectives; }
        public List<String> getDiscoveredAcronyms() { return discoveredAcronyms; }
        public void setDiscoveredAcronyms(List<String> discoveredAcronyms) {
            this.discoveredAcronyms = discoveredAcronyms == null ? new ArrayList<>() : discoveredAcronyms;
        }
        public boolean isLlmAssistUsed() { return llmAssistUsed; }
        public void setLlmAssistUsed(boolean llmAssistUsed) { this.llmAssistUsed = llmAssistUsed; }
        public String getLlmSummary() { return llmSummary; }
        public void setLlmSummary(String llmSummary) { this.llmSummary = llmSummary; }
        public PyqDsaTelemetry getDsaTelemetry() { return dsaTelemetry; }
        public void setDsaTelemetry(PyqDsaTelemetry dsaTelemetry) { this.dsaTelemetry = dsaTelemetry; }
    }
}
