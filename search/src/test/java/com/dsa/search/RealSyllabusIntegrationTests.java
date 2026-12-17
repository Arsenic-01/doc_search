package com.dsa.search;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.pyq.PyqAnalyzerProperties;
import com.dsa.search.pyq.PyqAnalyzerService;
import com.dsa.search.pyq.PyqModels.*;
import com.dsa.search.repository.DocumentRepository;
import com.dsa.search.service.DocumentService;
import com.dsa.search.service.ExtractedPage;
import com.dsa.search.service.PdfOcrService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration tests against the attached real 64-page university curriculum PDF
 * (SY_Syllabus-CSEAIML.pdf) verifying geometry extraction, FSM segmentation, subject catalog discovery,
 * two-stage isolation, cross-page continuation, unavailable-subject handling, and noise immunity.
 */
class RealSyllabusIntegrationTests {

    private static List<ExtractedPage> pdfPages;
    private static PyqAnalyzerService analyzerService;

    @BeforeAll
    static void loadRealPdfFixture() throws Exception {
        try (InputStream is = RealSyllabusIntegrationTests.class.getResourceAsStream("/fixtures/SY_Syllabus-CSEAIML.pdf")) {
            assertNotNull(is, "Test fixture SY_Syllabus-CSEAIML.pdf must exist on test classpath");
            byte[] bytes = is.readAllBytes();

            InvertedIndex idx = new InvertedIndex();
            DocumentRepository stubRepo = new DocumentRepository(new JdbcTemplate());
            DocumentService docService = new DocumentService(idx, stubRepo, new PdfOcrService(), new PyqAnalyzerProperties());

            pdfPages = docService.extractStructuredPages(bytes, false);
            analyzerService = new PyqAnalyzerService(idx, new PyqAnalyzerProperties());
        }
    }

    @Test
    void pageGeometryAndCatalogDiscoveryOnRealCurriculum() {
        assertEquals(64, pdfPages.size(), "Expected 64 physical pages in SY_Syllabus-CSEAIML.pdf");

        // Geometry & printed page number check (physical page 19 == printed page 18)
        ExtractedPage page19 = pdfPages.get(18);
        assertEquals(19, page19.getPageNumber());
        assertEquals("18", page19.getPrintedPageNumber());
        assertNotNull(page19.getBlocks());
        assertFalse(page19.getBlocks().isEmpty(), "Expected layout geometry blocks on page 19");

        DiscoverSubjectsRequest req = new DiscoverSubjectsRequest();
        req.setSyllabusPages(pdfPages);
        DiscoverSubjectsResponse catalog = analyzerService.discoverSubjects(req);

        assertTrue(catalog.getSubjectCount() >= 14, "Expected both Module III detailed subjects and Module IV catalog subjects");
        CatalogSubjectDto ml2301 = catalog.getSubjects().stream()
            .filter(s -> "ML2301".equalsIgnoreCase(s.getSubjectCode()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("ML2301 should be discovered"));
        assertTrue(ml2301.isDetailedSyllabusAvailable());
        assertEquals(19, ml2301.getFullStartPage());
        assertEquals(25, ml2301.getFullEndPage());
        assertEquals(20, ml2301.getTheoryStartPage());
        assertEquals(21, ml2301.getTheoryEndPage());
        assertEquals(6, ml2301.getUnitCount());

        CatalogSubjectDto ml2303 = catalog.getSubjects().stream()
            .filter(s -> "ML2303".equalsIgnoreCase(s.getSubjectCode()))
            .findFirst()
            .orElseThrow(() -> new AssertionError("ML2303 should be discovered"));
        assertTrue(ml2303.isDetailedSyllabusAvailable());
        assertEquals(31, ml2303.getFullStartPage());
        assertEquals(36, ml2303.getFullEndPage());
        assertEquals(31, ml2303.getTheoryStartPage());
        assertEquals(32, ml2303.getTheoryEndPage());
        assertEquals(6, ml2303.getUnitCount());
    }

    @Test
    void testA_DataStructuresTwoStageIsolation() {
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Data Structures");
        req.setSubjectCode("ML2301");
        req.setSyllabusPages(pdfPages);
        req.setAnalysisScope("THEORY");
        req.setPapers(List.of(
            new PyqPaperInput("2024 ESE", 2024, """
                ML2301 Data Structures
                Q1. Explain Stack and Queue operations using arrays and linked lists. [8]
                Q2. Explain BFS and DFS graph traversals and Prim's MST algorithm. [10]
                """),
            new PyqPaperInput("Unrelated OS", 2024, """
                ML2309 Operating Systems
                Q1. Explain Process Scheduling and Deadlocks. [10]
                """)
        ));

        AnalyzePyqResponse res = analyzerService.analyze(req);
        AnalysisPreview preview = res.getPreview();

        assertFalse(preview.isSubjectUnavailable());
        assertEquals("ML2301", preview.getDetectedSubjectCode());
        assertEquals("Pages 19–25", preview.getSelectedSyllabusRange());
        assertEquals("Pages 20–21", preview.getTheorySyllabusRange());

        assertEquals(6, res.getUnitBreakdown().size(), "Expected exactly 6 theory units for ML2301");
        assertEquals(6, preview.getExtractedSyllabusUnits().size());

        // Ensure practicals, project areas, references, and mapping matrices are excluded
        String allTopicText = res.getUnitBreakdown().stream()
            .flatMap(u -> u.getTopics().stream())
            .map(t -> (t.getUnitName() + " " + t.getTopicName()).toLowerCase())
            .collect(Collectors.joining(" | "));
        assertFalse(allTopicText.contains("finding nearest neighbours"), "Project areas must not leak into theory");
        assertFalse(allTopicText.contains("horwitz"), "Textbooks must not leak into theory");
        assertFalse(allTopicText.contains("articulation matrix"), "CO-PO matrix must not leak into theory");
        assertFalse(allTopicText.contains("implement kruskal"), "Practical list must not leak into theory");

        // Ensure unrelated paper was rejected and DS topics ranked cleanly
        assertEquals(1, preview.getAcceptedPapersCount());
        assertEquals(1, preview.getRejectedPapersCount());
        assertEquals(2, res.getRecommendedQuestions().size());
    }

    @Test
    void testB_OopAbbreviationAndCrossPageUnit1Continuation() {
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("OOP"); // Resolve via abbreviation without explicit subjectCode!
        req.setSyllabusPages(pdfPages);
        req.setAnalysisScope("THEORY");
        req.setPapers(List.of(
            new PyqPaperInput("2026 ESE", 2026, """
                Vishwakarma Institute of Technology Issue 01: Rev No. 00: Dt. 05/02/26
                ML2303: Object Oriented Programming
                Q1. Compare Byte stream and Character stream in Java. [5]
                Q2. Use Arrays class and write a program demonstrating Arrays.sort(), Arrays.binarySearch(), Arrays.fill(), Arrays.copyOf() and Arrays.toString(). [6]
                Q3. Explain Default constructor and Parameterized constructor with examples. [5]
                """)
        ));

        AnalyzePyqResponse res = analyzerService.analyze(req);
        AnalysisPreview preview = res.getPreview();

        assertFalse(preview.isSubjectUnavailable());
        assertEquals("ML2303", preview.getDetectedSubjectCode());
        assertEquals("Pages 31–36", preview.getSelectedSyllabusRange());
        assertEquals("Pages 31–32", preview.getTheorySyllabusRange());

        assertEquals(6, res.getUnitBreakdown().size(), "Expected exactly 6 theory units for ML2303");

        // Verify Unit 1 cross-page continuation (page 31 bottom -> page 32 top) stayed inside Unit 1!
        UnitAnalysis unit1 = res.getUnitBreakdown().get(0);
        assertTrue(unit1.getUnitName().toLowerCase().contains("unit 1"));
        String unit1Joined = unit1.getTopics().stream()
            .map(SyllabusTopic::getTopicName)
            .collect(Collectors.joining(" | "))
            .toLowerCase();
        assertTrue(unit1Joined.contains("instance methods in java"), "Unit 1 continuation on page 32 must be preserved inside Unit 1");
        assertTrue(unit1Joined.contains("constructors in java"), "Unit 1 continuation on page 32 must include Constructors in Java");
        assertTrue(unit1Joined.contains("parameterized constructor"), "Unit 1 continuation must preserve wrapped 'Parameterized constructor'");

        // Ensure valid programming question in a genuine theory paper remains valid
        assertEquals(3, res.getRecommendedQuestions().size(), "Valid theory exam programming question (Arrays class) must be retained");
        boolean alignedByteStream = res.getRecommendedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().contains("Byte stream")
                && q.getMatchedUnit().toLowerCase().contains("unit 2"));
        assertTrue(alignedByteStream, "Byte stream question should align to OOP Unit 2");
    }

    @Test
    void testC_AdvancedDataStructuresUnavailableNeverFallsBackToMl2301() {
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Advanced Data Structures");
        req.setSyllabusPages(pdfPages);
        req.setPapers(List.of(
            new PyqPaperInput("2025", 2025, "ML2301 Data Structures\nQ1. Explain Stack operations. [8]")
        ));

        AnalyzePyqResponse res = analyzerService.analyze(req);
        AnalysisPreview preview = res.getPreview();

        assertTrue(preview.isSubjectUnavailable(), "ML2307 detailed syllabus is absent and must be flagged unavailable");
        assertEquals("ML2307", preview.getDetectedSubjectCode(), "Must resolve Advanced Data Structures to ML2307");
        assertTrue(res.getUnitBreakdown().isEmpty(), "Must never fall back to ML2301 topics");
        assertTrue(res.getRecommendedQuestions().isEmpty(), "Must not fabricate recommendations from fallback subject");
        assertTrue(
            preview.getWarnings().stream().anyMatch(w -> w.toLowerCase().contains("unavailable")),
            "Must clearly warn user that detailed syllabus is unavailable"
        );
    }

    @Test
    void testD_RepeatedInstitutionalNoiseAndSubjectVocabularyIsolation() {
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Object-Oriented Programming");
        req.setSubjectCode("ML2303");
        req.setSyllabusPages(pdfPages);
        req.setPapers(List.of(
            new PyqPaperInput("2026 Paper 1", 2026, """
                Vishwakarma Institute of Technology Issue 01: Rev No. 00: Dt. 05/02/26 FF No.868
                Bansilal Ramnath Agarwal Charitable Trust's
                Examination: ESE Year: 2026-27 Branch: CSE(AI&ML)
                Subject: Object Oriented Programming Subject Code: ML2303
                Instructions to Candidate: 1. All questions are compulsory. 2. Neat diagrams must be drawn.
                Q1. Explain Interface and Abstract Class differences with Java examples. [6]
                Q2. Explain Checked vs Unchecked Exceptions and User-defined Exception. [6]
                """),
            new PyqPaperInput("2026 Paper 2", 2026, """
                Vishwakarma Institute of Technology Issue 01: Rev No. 00: Dt. 05/02/26 FF No.868
                Bansilal Ramnath Agarwal Charitable Trust's
                Examination: ESE Year: 2026-27 Branch: CSE(AI&ML)
                Subject: Object Oriented Programming Subject Code: ML2303
                Instructions to Candidate: 1. All questions are compulsory. 2. Neat diagrams must be drawn.
                Q1. Compare Checked vs Unchecked Exceptions and User-defined Exception handling. [6]
                """)
        ));

        AnalyzePyqResponse res = analyzerService.analyze(req);

        for (QuestionCluster qc : res.getRecommendedQuestions()) {
            String lower = qc.getCanonicalQuestion().toLowerCase();
            assertFalse(lower.contains("vishwakarma"), "Institute header leaked into PYQ cluster: " + qc.getCanonicalQuestion());
            assertFalse(lower.contains("charitable trust"), "Trust name leaked into PYQ cluster");
            assertFalse(lower.contains("all questions are compulsory"), "Exam instructions leaked into PYQ cluster");
            assertFalse(lower.contains("articulation matrix"), "Mapping matrix leaked into PYQ cluster");
        }

        // Verify subject-specific vocabulary isolation: acronyms from other subjects (e.g. ADT/BST from ML2301, SDG from matrices)
        // must NOT pollute ML2303 learned acronyms!
        Set<String> learned = new LinkedHashSet<>(res.getDiscoveredAcronyms());
        String joinedAcronyms = String.join(" | ", learned).toUpperCase();
        assertFalse(joinedAcronyms.contains("SDG ="), "Institutional SDG acronym must not be learned into OOP vocabulary");
        assertFalse(joinedAcronyms.contains("ADT ="), "ML2301 ADT acronym must not leak into ML2303 vocabulary");
    }
}
