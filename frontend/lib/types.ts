export interface LineSnippet {
  lineNumber: number;
  text: string;
}

export interface PageMatch {
  pageNumber: number;
  matchCount: number;
  snippets: LineSnippet[];
}

export interface SearchResultItem {
  rank: number;
  documentName: string;
  pageMatches: PageMatch[];
  score: number;
  suggestion?: string | null;
}

export interface WordSuggestion {
  word: string;
  frequency: number;
}

export interface IndexTelemetry {
  documentCount: number;
  totalPagesIndexed: number;
  vocabularySize: number;
  hashBucketCount: number;
  hashLoadFactor: number;
  hashMaxChainLength: number;
  trieNodeCount: number;
  bloomFillRatio: number;
}

export interface ExtractedPage {
  pageNumber: number;
  text: string;
  ocrUsed: boolean;
  ocrConfidence: number;
  textQualityScore: number;
  warnings: string[];
}

export interface PyqPaperInput {
  paperId?: string;
  paperLabel: string;
  year: number;
  session?: string;
  rawText: string;
  pages?: ExtractedPage[];
}

export interface ParsedQuestion {
  id: string;
  paperId?: string;
  paperLabel: string;
  sourceDocument?: string;
  pageNumber?: number;
  year: number;
  session?: string;
  subjectName?: string;
  subjectCode?: string;
  questionNumber: string;
  marks: number;
  rawText: string;
  cleanStem: string;
  orOption: boolean;
  orGroupId?: string | null;
  questionType: "CONCEPTUAL" | "NUMERICAL" | "DERIVATION" | "COMPARISON" | string;
  questionIntent?: string;
  extractionConfidence?: number;
}

export interface ScoreBreakdown {
  repeatScore: number;
  marksScore: number;
  recencyScore: number;
  syllabusScore: number;
  cohesionScore: number;
  profBoostScore: number;
}

export interface QuestionCluster {
  clusterId: string;
  rank: number;
  canonicalQuestion: string;
  questionType: string;
  questionIntent?: string;
  priorityTier:
    | "MUST_PRACTICE"
    | "PROF_FOCUS"
    | "HIGH_YIELD"
    | "TRENDING"
    | "SINGLE_EXAM"
    | "OUTSIDE_SYLLABUS"
    | "SYLLABUS_GAP"
    | "EXCLUDED"
    | string;
  priorityScore: number;
  repeatCount: number;
  rawOccurrenceCount?: number;
  distinctYears: number[];
  distinctSessions?: string[];
  averageMarks: number;
  totalMarks: number;
  matchedUnit: string;
  matchedTopic: string;
  secondaryTopics?: string[];
  syllabusConfidence: number;
  alignmentStatus?:
    | "CONFIRMED_IN_SYLLABUS"
    | "PROBABLY_IN_SYLLABUS"
    | "AMBIGUOUS"
    | "OUTSIDE_SYLLABUS"
    | "EXCLUDED_BY_PROF"
    | "NEWLY_MODIFIED"
    | string;
  alignmentExplanation?: string;
  clusterCohesion?: number;
  averageExtractionConfidence?: number;
  syntheticPrompt?: boolean;
  profAdjusted: boolean;
  profAdjustmentNote?: string | null;
  recommendationReason: string;
  variations: ParsedQuestion[];
  scoreBreakdown: ScoreBreakdown;
  textbookReferences: SearchResultItem[];
}

export interface SyllabusTopic {
  id: string;
  unitName: string;
  topicName: string;
  parentTopic?: string | null;
  subtopics?: string[];
  sourcePage?: number;
  rawLine: string;
  profStatus: "NORMAL" | "BOOSTED" | "MODIFIED" | "EXCLUDED" | string;
  profReason?: string | null;
  matchedQuestionCount: number;
  totalMarksSeen: number;
  coverageStatus: "HIGH_YIELD" | "COVERED" | "DUE_GAP" | "EXCLUDED" | string;
  gapReason?: string | null;
}

export interface UnitAnalysis {
  unitName: string;
  topicCount: number;
  coveredTopicCount: number;
  questionCount: number;
  totalMarks: number;
  weightagePercent: number;
  likelihoodBand?: string;
  topics: SyllabusTopic[];
}

export interface ProfDirectiveSummary {
  rawLine: string;
  directiveType: "BOOST" | "EXCLUDE" | "MODIFIED" | "STYLE_PREFERENCE" | string;
  targetConcept: string;
  matchedTopics: string[];
  affectedQuestionCount: number;
}

export interface CatalogSubjectDto {
  catalogId: string;
  subjectCode?: string | null;
  subjectName: string;
  semesterOrModule?: string | null;
  aliases: string[];
  fullStartPage: number;
  fullEndPage: number;
  theoryStartPage: number;
  theoryEndPage: number;
  catalogPage: number;
  detailedSyllabusAvailable: boolean;
  unitCount: number;
  practicalCount: number;
  confidence: number;
}

export interface DiscoverSubjectsResponse {
  pageCount: number;
  subjectCount: number;
  detailedSubjectCount: number;
  subjects: CatalogSubjectDto[];
  warnings: string[];
}

export interface SubjectCandidateDto {
  candidateId: string;
  subjectCode?: string | null;
  subjectName: string;
  startPage: number;
  endPage: number;
  theoryStartPage?: number;
  theoryEndPage?: number;
  detailedSyllabusAvailable?: boolean;
  matchScore: number;
  matchReason: string;
}

export interface PaperProcessingSummary {
  paperId: string;
  paperLabel: string;
  sourceDocument: string;
  detectedSubjectName?: string | null;
  detectedSubjectCode?: string | null;
  year?: number | null;
  session?: string | null;
  pageStart: number;
  pageEnd: number;
  status: "ACCEPTED" | "REJECTED_UNRELATED" | "AMBIGUOUS" | "DUPLICATE_REMOVED" | string;
  reason: string;
  extractedQuestionCount: number;
  duplicateOf?: string | null;
}

export interface AnalysisPreview {
  detectedSubjectName: string;
  detectedSubjectCode?: string | null;
  selectedSyllabusRange: string;
  theorySyllabusRange?: string | null;
  analysisScope?: "THEORY" | "PRACTICAL" | "BOTH" | string;
  subjectUnavailable?: boolean;
  multiSubjectSyllabus: boolean;
  requiresSubjectConfirmation: boolean;
  subjectCandidates: SubjectCandidateDto[];
  discoveredSubjects?: CatalogSubjectDto[];
  extractedSyllabusUnits: string[];
  syllabusTopicsCount: number;
  paperSummaries: PaperProcessingSummary[];
  acceptedPapersCount: number;
  rejectedPapersCount: number;
  ambiguousPapersCount: number;
  duplicatePapersRemoved: number;
  noiseLinesRemoved: number;
  totalQuestionsExtracted: number;
  lowConfidenceQuestionCount: number;
  extractedQuestions?: ParsedQuestion[];
  indexedDocuments?: string[];
  warnings: string[];
}

export interface PyqDsaTelemetry {
  totalPapers: number;
  totalParsedQuestions: number;
  totalSyllabusTopics: number;
  clusterCount: number;
  dsuUnionOperations: number;
  dsuCohesionRejections?: number;
  similarityEdges: number;
  tfidfVocabularySize: number;
  trieNodeCount: number;
  analysisTimeMs: number;
}

export interface AnalyzePyqResponse {
  subject: string;
  subjectCode?: string | null;
  syllabusCoveragePercent: number;
  mustPracticeCount: number;
  preview?: AnalysisPreview;
  recommendedQuestions: QuestionCluster[];
  gapPracticePrompts: QuestionCluster[];
  excludedQuestions: QuestionCluster[];
  unitBreakdown: UnitAnalysis[];
  profDirectives: ProfDirectiveSummary[];
  discoveredAcronyms?: string[];
  dsaTelemetry: PyqDsaTelemetry;
  llmAssistUsed?: boolean;
  llmSummary?: string | null;
}
