package com.dsa.search;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.core.SearchResult;
import com.dsa.search.core.ds.BloomFilter;
import com.dsa.search.core.ds.DisjointSetUnion;
import com.dsa.search.core.ds.MyHashTable;
import com.dsa.search.core.ds.Trie;
import com.dsa.search.pyq.PyqAnalyzerService;
import com.dsa.search.pyq.PyqModels.AnalyzePyqRequest;
import com.dsa.search.pyq.PyqModels.AnalyzePyqResponse;
import com.dsa.search.pyq.PyqModels.PyqPaperInput;
import com.dsa.search.pyq.PyqModels.QuestionCluster;
import com.dsa.search.repository.DocumentRepository;
import com.dsa.search.service.DocumentService;
import com.dsa.search.service.PdfOcrService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DsaAndPyqTests {

    @Test
    void hashTableHandlesDigitsResizingAndRemoval() {
        MyHashTable<String, Integer> table = new MyHashTable<>(4);
        for (int i = 0; i < 40; i++) {
            table.put("3nf_" + i, i);
        }
        assertEquals(40, table.size());
        assertEquals(17, table.get("3nf_17"));
        assertTrue(table.remove("3nf_17"));
        assertNull(table.get("3nf_17"));
        assertEquals(39, table.size());
    }

    @Test
    void bloomFilterHasZeroFalseNegatives() {
        BloomFilter bf = new BloomFilter(2048);
        bf.add("banker");
        bf.add("3nf");
        bf.add("quicksort");
        assertTrue(bf.mightContain("banker"));
        assertTrue(bf.mightContain("3nf"));
        assertTrue(bf.mightContain("quicksort"));
    }

    @Test
    void trieSuggestsRankedPrefixes() {
        Trie trie = new Trie();
        trie.insert("banker");
        trie.insert("banker");
        trie.insert("banker");
        trie.insert("banking");
        trie.insert("bandwidth");

        List<Trie.WordSuggestion> suggestions = trie.suggest("ban", 2);
        assertEquals(2, suggestions.size());
        assertEquals("banker", suggestions.get(0).getWord());
        assertEquals(3, suggestions.get(0).getFrequency());
    }

    @Test
    void disjointSetUnionClustersWithPathCompression() {
        DisjointSetUnion dsu = new DisjointSetUnion(5);
        assertTrue(dsu.union(0, 1));
        assertTrue(dsu.union(1, 2));
        assertFalse(dsu.union(0, 2));
        assertEquals(dsu.find(0), dsu.find(2));
        assertEquals(3, dsu.getComponentCount());

        Map<Integer, List<Integer>> clusters = dsu.getClusters();
        assertEquals(3, clusters.size());
    }

    @Test
    void invertedIndexSupportsTwoPointerAndPhraseSearchAndXssSafety() {
        InvertedIndex index = new InvertedIndex();
        String[] page1 = {
            "Deadlock avoidance uses <script>alert(1)</script> Banker algorithm.",
            "Safe sequence verification in operating systems."
        };
        index.cachePageLines("OS_Book.pdf", 1, page1);
        for (int lineIdx = 0; lineIdx < page1.length; lineIdx++) {
            String[] words = page1[lineIdx].split("\\s+");
            for (int wIdx = 0; wIdx < words.length; wIdx++) {
                index.addWord(words[wIdx], 1, "OS_Book.pdf", lineIdx + 1, wIdx + 1);
            }
        }
        index.incrementTotalPages();

        List<SearchResult> multi = index.search("deadlock banker");
        assertEquals(1, multi.size());
        assertEquals("OS_Book.pdf", multi.get(0).getDocumentName());
        String snippet = multi.get(0).getPageMatches().get(0).getSnippets().get(0).getText();
        assertFalse(snippet.contains("<script>"));
        assertTrue(snippet.contains("&lt;script&gt;"));
        assertTrue(snippet.contains("<mark>Banker</mark>"));

        List<SearchResult> phraseHit = index.search("\"safe sequence\"");
        assertEquals(1, phraseHit.size());

        List<SearchResult> phraseMiss = index.search("\"banker safe\"");
        assertTrue(phraseMiss.isEmpty());

        List<SearchResult> typo = index.search("bankr");
        assertEquals(1, typo.size());
        assertEquals("banker", typo.get(0).getSuggestion());

        assertTrue(index.removeDocument("OS_Book.pdf"));
        assertTrue(index.search("banker").isEmpty());
    }

    @Test
    void pyqAnalyzerClustersRepeatsAppliesProfDirectivesAndLinksTextbooks() {
        InvertedIndex index = new InvertedIndex();
        String[] lines = {
            "Chapter 7: Deadlock Avoidance and Banker's Algorithm",
            "The safety algorithm checks if a safe sequence exists."
        };
        index.cachePageLines("Galvin_OS.pdf", 42, lines);
        for (int i = 0; i < lines.length; i++) {
            String[] words = lines[i].split("\\s+");
            for (int j = 0; j < words.length; j++) {
                index.addWord(words[j], 42, "Galvin_OS.pdf", i + 1, j + 1);
            }
        }
        index.incrementTotalPages();

        PyqAnalyzerService service = new PyqAnalyzerService(index);
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Operating Systems");
        req.setSyllabusText(
            "Unit 1: Process Scheduling\n" +
            "FCFS, SJF, Round Robin\n\n" +
            "Unit 2: Deadlocks\n" +
            "Banker's Algorithm, Deadlock Prevention\n\n" +
            "Unit 3: Virtual Memory\n" +
            "Paging, LRU Page Replacement, Thrashing\n"
        );
        req.setPapers(List.of(
            new PyqPaperInput("2022", 2022,
                "Q1. Explain Banker's algorithm for deadlock avoidance and compute safe sequence. [10]\n" +
                "Q2. What is Thrashing? Explain working set model. [5]"),
            new PyqPaperInput("2023", 2023,
                "Q1. Solve the safety sequence using Banker's algorithm for the given allocation matrix. [10]\n" +
                "Q2. Discuss Thrashing in virtual memory. [5]"),
            new PyqPaperInput("2024", 2024,
                "Q1. Explain safety algorithm in Banker's algorithm with an example. [10]\n" +
                "Q2. Calculate page faults using LRU page replacement algorithm. [10]")
        ));
        req.setProfNotes(
            "Prof stressed Banker's algorithm numerical very important\n" +
            "Skip Thrashing (removed from syllabus)\n" +
            "Added: Completely Fair Scheduler (CFS)\n"
        );
        req.setTopK(10);

        AnalyzePyqResponse res = service.analyze(req);

        assertFalse(res.getRecommendedQuestions().isEmpty());
        QuestionCluster top = res.getRecommendedQuestions().get(0);
        assertTrue(top.getCanonicalQuestion().toLowerCase().contains("banker"));
        assertEquals(3, top.getRepeatCount());
        assertTrue(top.isProfAdjusted());
        assertFalse(top.getTextbookReferences().isEmpty());
        assertEquals("Galvin_OS.pdf", top.getTextbookReferences().get(0).getDocumentName());

        // Thrashing should be cleanly filtered into excludedQuestions
        assertFalse(res.getExcludedQuestions().isEmpty());
        assertTrue(res.getExcludedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().toLowerCase().contains("thrashing")));

        // Newly added CFS topic should surface in gapPracticePrompts
        assertTrue(res.getGapPracticePrompts().stream()
            .anyMatch(g -> g.getMatchedTopic().toLowerCase().contains("fair scheduler")));
    }

    @Test
    void ocrExtractsAndIndexesScannedImageOnlyPdf() throws Exception {
        // Create an image-only PDF (no selectable text layer) to force the OCR pipeline
        BufferedImage scan = new BufferedImage(1200, 500, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = scan.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, scan.getWidth(), scan.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.BLACK);
        g.setFont(new Font("SansSerif", Font.BOLD, 30));
        g.drawString("Q1. Explain Bankers algorithm for deadlock avoidance. [10]", 60, 140);
        g.drawString("Q2. Calculate page faults using LRU replacement. [10]", 60, 240);
        g.dispose();

        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDImageXObject pdImage = LosslessFactory.createFromImage(doc, scan);
            try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                content.drawImage(pdImage, 30, 420, 520, 220);
            }
            doc.save(baos);
            pdfBytes = baos.toByteArray();
        }

        InvertedIndex index = new InvertedIndex();
        DocumentRepository repo = new DocumentRepository(new JdbcTemplate()) {
            @Override
            public long saveDocument(String title) { return 1L; }
            @Override
            public void savePage(long documentId, int pageNumber, String content) {}
            @Override
            public int deleteDocumentByTitle(String title) { return 0; }
        };
        DocumentService docService = new DocumentService(index, repo, new PdfOcrService());

        MockMultipartFile file = new MockMultipartFile(
            "file",
            "scanned_pyq_2024.pdf",
            "application/pdf",
            pdfBytes
        );

        Map<String, Object> extracted = docService.extractTextFromPdf(file, false);
        String text = String.valueOf(extracted.get("text")).toLowerCase(Locale.ROOT);
        @SuppressWarnings("unchecked")
        List<Integer> ocrPages = (List<Integer>) extracted.get("ocrPagesUsed");
        assertEquals(List.of(1), ocrPages);
        assertEquals(PdfOcrService.ENGINE_NAME, extracted.get("ocrEngine"));
        assertTrue(text.contains("bankers") || text.contains("banker"), "Expected OCR text to contain 'banker', got: " + text);
        assertTrue(text.contains("deadlock"), "Expected OCR text to contain 'deadlock', got: " + text);

        Map<String, Object> indexed = docService.processPdf(file, false);
        assertEquals(List.of(1), indexed.get("ocrPagesUsed"));
        assertFalse(index.search("deadlock").isEmpty());
    }

    @Test
    void parsersStripCollegeBoilerplateAndSplitTabularUniversityPapers() {
        String messySyllabus =
            "Vishwakarma Institute of Technology, Pune-411037\n"
                + "Subject Code: ML2303 Object Oriented Programming\n"
                + "Unit 1: Java Fundamentals\n"
                + "Arrays, Strings, Command Line Arguments\n"
                + "Unit 2: File Handling and Streams\n"
                + "Byte Stream, Character Stream, Serialization\n";

        String messyPaper =
            "Vishwakarma Institute of Technology Issue 01:Rey No.00:Dt.05/02/26 FF No.868 -Title: Question Paper\n"
                + "VISHWAKARMAINISTITUTE OF TECHNOLOGY,PUNE-411037. Bansilal Ramnath Agarwal CharitableTrust's\n"
                + "1251036427 (An Autonomous Institute Affiliated to Savitribai Phule Pune University) Examination:ESE Year:2026-27\n"
                + "Branch:CSEAI &ML Subject:Object Oriented Programming Subject Code:ML2303 Day&Dac:2711126,fiday Time:2 hrs\n"
                + "LtooiPm InstructionsAo Candidate 1.All questions are compulsory. 2.Neat diagrams must be drawn wherever necessary. 3.Figures to the right indicate full marks. Q. CO BT* N. No Leve Max\n"
                + "Solve the following two compulsory questions. 10 A Compare and contrast Byte stream and character stream. 5 B. 4 Use Arrays class and write a program demonstrating Arrays.sort(); 5 Arrays.binarySearch(Arrays.fill()),Arrays.copyOf() andArrays.toString. 6\n";

        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("OOP ML2303");
        req.setSyllabusText(messySyllabus);
        req.setPapers(List.of(new PyqPaperInput("ESE 2026", 2026, messyPaper)));
        req.setTopK(10);

        AnalyzePyqResponse res = service.analyze(req);

        assertEquals(2, res.getRecommendedQuestions().size(),
            "Should split into exactly 2 clean questions and exclude college header");
        assertTrue(res.getRecommendedQuestions().stream()
            .noneMatch(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("vishwakarma")));
        assertTrue(res.getRecommendedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().contains("Byte stream")
                && q.getMatchedUnit().contains("File Handling and Streams")
                && q.getMatchedTopic().toLowerCase(Locale.ROOT).contains("stream")));
        assertTrue(res.getRecommendedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().contains("Arrays.sort")
                && q.getMatchedTopic().toLowerCase(Locale.ROOT).contains("arrays")));
    }

    @Test
    void ocrNoiseCleanupSamePageTextbookFilterAndSinglePaperCalibration() {
        String syllabus =
            "Subject Code: ML2303 Object Oriented Programming\n"
                + "Unit 1: Object-Oriented Programming and Java Basics\n"
                + "Inheritance, Polymorphism, Method Overloading, Method Overriding\n"
                + "Unit 2: Arrays, Strings, and Methods\n"
                + "Arrays class, Arrays.sort, Arrays.fill, Arrays.toString\n";

        String noisyPaper =
            "Subject: Object Oriented Programming Subject Code: ML2303 Examination: ESE 2026\n"
                + "Solve thefollowing two compulsoryquestions.\n"
                + "questions out of three questions.\n"
                + "N. No Leve Max I marks\n"
                + "10 A 3 Java. Discuss the important features of Object-Oriented Programming (OOP) in 5\n"
                + "3 Develop a Java program to implement polymorphism using a superclass 5 implementation of a calculateSalaryOmethod. 5\n"
                + "4 Use Arrays class and write a program demonstrating Arrays.sortO, Arrays.filO and Arrays.toSuringO. 5\n";

        InvertedIndex index = new InvertedIndex();
        // Unrelated IEEE paper has "three" on page 2 and "invalid" on page 4 — should NOT match "polymorphism" or "Arrays"
        addTestPage(index, "Prompt2Sketch_IEEE_Final_compressed.pdf", 2, "three different sketch proposals");
        addTestPage(index, "Prompt2Sketch_IEEE_Final_compressed.pdf", 4, "invalid stroke geometry");
        // Actual textbook has "inheritance" and "polymorphism" on DIFFERENT pages vs SAME page
        addTestPage(index, "Java_Textbook.pdf", 1, "inheritance in object oriented programming");
        addTestPage(index, "Java_Textbook.pdf", 2, "polymorphism calculateSalary method overriding");
        addTestPage(index, "Java_Textbook.pdf", 5, "Arrays sort fill toString binarySearch in java");

        PyqAnalyzerService service = new PyqAnalyzerService(index);
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("OOP ML2303");
        req.setSyllabusText(syllabus);
        req.setPapers(List.of(new PyqPaperInput("ESE 2026", 2026, noisyPaper)));
        req.setAllowedTextbookDocuments(List.of("Java_Textbook.pdf"));
        req.setTopK(10);

        AnalyzePyqResponse res = service.analyze(req);

        assertFalse(res.getRecommendedQuestions().isEmpty(), "Should extract real questions");
        assertTrue(res.getRecommendedQuestions().stream().noneMatch(q ->
            q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("compulsoryquestions")
                || q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("leve max")
                || q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("questions out of")
        ), "Must strip fused instruction/table-header noise");

        assertTrue(res.getRecommendedQuestions().stream().anyMatch(q ->
            q.getCanonicalQuestion().contains("calculateSalary()")
        ), "Should repair calculateSalaryOmethod -> calculateSalary() method");

        assertTrue(res.getRecommendedQuestions().stream().anyMatch(q ->
            q.getCanonicalQuestion().contains("Arrays.sort()")
                && q.getCanonicalQuestion().contains("Arrays.fill()")
                && q.getCanonicalQuestion().contains("Arrays.toString()")
        ), "Should repair Arrays.*O OCR artifacts");

        // Single-paper calibration: no non-prof question should be labeled MUST_PRACTICE from 1 paper
        assertTrue(res.getRecommendedQuestions().stream()
            .filter(q -> !"PROF_FOCUS".equals(q.getPriorityTier()))
            .allMatch(q -> "SINGLE_EXAM".equals(q.getPriorityTier()) || "OUTSIDE_SYLLABUS".equals(q.getPriorityTier())),
            "Single-paper questions should be labeled SINGLE_EXAM or OUTSIDE_SYLLABUS, not MUST_PRACTICE");

        assertTrue(res.getUnitBreakdown().stream()
            .anyMatch(u -> "SINGLE_PAPER_BASELINE".equals(u.getLikelihoodBand())),
            "Single-paper unit breakdown should use SINGLE_PAPER_BASELINE likelihoodBand");

        // Textbook filter & same-page co-occurrence
        assertTrue(res.getRecommendedQuestions().stream()
            .flatMap(q -> q.getTextbookReferences().stream())
            .noneMatch(ref -> ref.getDocumentName().contains("Prompt2Sketch")),
            "Filtered textbook list must exclude Prompt2Sketch PDF");
    }

    private static void addTestPage(InvertedIndex index, String doc, int page, String text) {
        index.cachePageLines(doc, page, new String[]{text});
        String[] words = text.split("\\s+");
        for (int i = 0; i < words.length; i++) {
            index.addWord(words[i], page, doc, 1, i);
        }
    }
}
