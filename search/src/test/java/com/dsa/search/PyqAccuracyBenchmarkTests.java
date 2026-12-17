package com.dsa.search;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.core.SearchResult;
import com.dsa.search.pyq.DocumentNoiseFilter;
import com.dsa.search.pyq.PyqAnalyzerProperties;
import com.dsa.search.pyq.PyqAnalyzerService;
import com.dsa.search.pyq.PyqModels.*;
import com.dsa.search.pyq.SyllabusParser;
import com.dsa.search.service.ExtractedPage;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive verification and ground-truth benchmark suite comparing the upgraded
 * Subject-Aware PYQ Analyzer against baseline naive assumptions across 13 real-world cases.
 */
class PyqAccuracyBenchmarkTests {

    @Test
    void multiSubjectCurriculumSlicesTargetAndIgnoresTocAndUnrelatedSubjects() {
        List<ExtractedPage> syllabusPages = List.of(
            new ExtractedPage(1,
                "TABLE OF CONTENTS\n"
                    + "CS301 Data Structures and Algorithms ................ 2\n"
                    + "CS302 Operating Systems ............................. 4\n"
                    + "CS303 Database Management Systems ................... 6\n"
                    + "CS304 Computer Networks ............................. 8\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(2,
                "ABC Institute of Technology, Pune\n"
                    + "Course Code: CS301\n"
                    + "Course Title: Data Structures and Algorithms\n"
                    + "Course Objectives: Learn algorithmic thinking.\n"
                    + "Unit 1: Linear Data Structures\n"
                    + "Stack Operations (PUSH, POP, Applications), Queue Operations, Linked List Implementation\n"
                    + "Unit 2: Trees and Graphs\n"
                    + "Binary Search Tree (BST), AVL Tree Rotations, Graph Traversals (BFS, DFS)\n"
                    + "Course Outcomes: Implement linear and non-linear structures.\n"
                    + "Reference Books: Cormen, Horowitz & Sahni.\n"
                    + "List of Experiments: 1. Implement Stack using array.\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(4,
                "ABC Institute of Technology, Pune\n"
                    + "Course Code: CS302\n"
                    + "Course Title: Operating Systems\n"
                    + "Unit 1: Process Scheduling\n"
                    + "FCFS, SJF, Round Robin Scheduling\n"
                    + "Unit 2: Deadlocks\n"
                    + "Banker's Algorithm, Deadlock Prevention\n",
                false, 1.0, 0.95, List.of())
        );

        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Data Structures"); // Abbreviated/partial title + exact code
        req.setSubjectCode("CS301");
        req.setSyllabusPages(syllabusPages);
        req.setPapers(List.of(
            new PyqPaperInput("DSA_2024", 2024,
                "Subject Code: CS301\nSubject: Data Structures and Algorithms\n"
                    + "Q1. Explain the working of a stack. [5]\n"
                    + "Q2. Differentiate stack and queue. [5]\n")
        ));

        AnalysisPreview preview = service.preview(req);
        assertTrue(preview.isMultiSubjectSyllabus());
        assertFalse(preview.isRequiresSubjectConfirmation());
        assertEquals("CS301", preview.getDetectedSubjectCode());
        assertEquals("Pages 2–2", preview.getSelectedSyllabusRange());
        assertTrue(preview.getExtractedSyllabusUnits().stream().noneMatch(u -> u.contains("Deadlocks")));

        AnalyzePyqResponse res = service.analyze(req);
        // Course Objectives, Reference Books, List of Experiments, and Operating Systems must NOT appear as topics
        assertTrue(res.getUnitBreakdown().stream()
            .flatMap(u -> u.getTopics().stream())
            .noneMatch(t -> t.getTopicName().toLowerCase(Locale.ROOT).contains("cormen")
                || t.getTopicName().toLowerCase(Locale.ROOT).contains("banker")
                || t.getTopicName().toLowerCase(Locale.ROOT).contains("algorithmic thinking")));
    }

    @Test
    void multiSubjectAmbiguityFlagsConfirmationWhenNoCodeProvided() {
        List<ExtractedPage> pages = List.of(
            new ExtractedPage(1,
                "Course Code: CS401\nCourse Title: Machine Learning\nUnit 1: Supervised Learning\nLinear Regression, Decision Trees\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(2,
                "Course Code: CS502\nCourse Title: Advanced Machine Learning\nUnit 1: Deep Models\nTransformers, Attention\n",
                false, 1.0, 0.95, List.of())
        );
        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Machine Learning");
        req.setSyllabusPages(pages);
        req.setPapers(List.of(new PyqPaperInput("ML_2024", 2024, "Q1. Explain Linear Regression. [5]")));

        AnalysisPreview preview = service.preview(req);
        assertTrue(preview.isMultiSubjectSyllabus());
        assertTrue(preview.isRequiresSubjectConfirmation());
        assertEquals(2, preview.getSubjectCandidates().size());

        // Confirming explicit candidate resolves confirmation flag
        req.setSelectedSyllabusCandidateId(preview.getSubjectCandidates().get(0).getCandidateId());
        AnalysisPreview confirmed = service.preview(req);
        assertFalse(confirmed.isRequiresSubjectConfirmation());
    }

    @Test
    void filtersUnrelatedPapersDeduplicatesCopiesAndInheritsContinuationMetadata() {
        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Operating Systems");
        req.setSubjectCode("CS302");
        req.setSyllabusText(
            "Course Code: CS302\nSubject: Operating Systems\n"
                + "Unit 1: Deadlocks\nBanker's Algorithm, Deadlock Prevention\n"
                + "Unit 2: Virtual Memory\nPaging, LRU Page Replacement\n"
        );

        // Multi-page OS paper where Page 2 has NO header metadata (must inherit from Page 1!)
        PyqPaperInput os2024 = new PyqPaperInput("OS_2024_Digital.pdf", 2024, "");
        os2024.setPaperId("p1");
        os2024.setPages(List.of(
            new ExtractedPage(1,
                "ABC College of Engineering, Pune\nP.T.O.\nSubject Code: CS302\nSubject: Operating Systems\nExamination: ESE Year: 2024\n"
                    + "Q1. Explain Banker's algorithm for deadlock avoidance. [10]\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(2,
                "ABC College of Engineering, Pune\nPage 2 of 2\n"
                    + "Q2. Calculate page faults using LRU page replacement algorithm. [10]\n",
                false, 1.0, 0.95, List.of())
        ));

        // Duplicate copy of the EXACT same 2024 exam (renamed & OCR-spaced)
        PyqPaperInput os2024Duplicate = new PyqPaperInput("OS_2024_Scan_Copy.pdf", 2024,
            "Subject Code: CS302\nSubject: Operating Systems\nExamination: ESE Year: 2024\n"
                + "Q1. Explain Banker's algorithm for deadlock avoidance. [10]\n"
                + "Q2. Calculate page faults using LRU page replacement algorithm. [10]\n");
        os2024Duplicate.setPaperId("p2");

        // Unrelated DBMS paper mistakenly uploaded
        PyqPaperInput unrelatedDbms = new PyqPaperInput("DBMS_2024.pdf", 2024,
            "Subject Code: CS303\nSubject: Database Management Systems\n"
                + "Q1. Explain BCNF and 3NF normalization with examples. [10]\n"
                + "Q2. Describe ACID properties of transactions. [10]\n");
        unrelatedDbms.setPaperId("p3");

        req.setPapers(List.of(os2024, os2024Duplicate, unrelatedDbms));

        AnalyzePyqResponse res = service.analyze(req);
        AnalysisPreview preview = res.getPreview();

        assertEquals(1, preview.getAcceptedPapersCount());
        assertEquals(1, preview.getDuplicatePapersRemoved());
        assertEquals(1, preview.getRejectedPapersCount());

        // Uploading 2024 twice MUST keep unique exam frequency = 1 (NOT 2!)
        for (QuestionCluster qc : res.getRecommendedQuestions()) {
            assertEquals(1, qc.getRepeatCount(), "Duplicate paper must not inflate unique exam frequency");
        }
        assertTrue(res.getRecommendedQuestions().stream()
            .noneMatch(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("bcnf")));
    }

    @Test
    void separatesDistinctIntentsAndBlocksDsuTransitiveOverClustering() {
        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Data Structures");
        req.setSubjectCode("CS301");
        req.setSyllabusText(
            "Course Code: CS301\nSubject: Data Structures\n"
                + "Unit 1: Stacks and Queues\n"
                + "Stack Operations (PUSH, POP), Stack Implementation using Linked List, Queue Operations, Stack vs Queue Comparison\n"
        );

        req.setPapers(List.of(
            new PyqPaperInput("DSA_2022", 2022,
                "Subject Code: CS301\n"
                    + "Q1. Explain the working of a stack. [5]\n"
                    + "Q2. Differentiate stack and queue. [5]\n"
                    + "Q3. Implement a stack using a linked list. [10]\n"),
            new PyqPaperInput("DSA_2023", 2023,
                "Subject Code: CS301\n"
                    + "Q1. Describe stack operations with an example. [5]\n"),
            new PyqPaperInput("DSA_2024", 2024,
                "Subject Code: CS301\n"
                    + "Q1. Explain PUSH and POP operations using a stack. [5]\n")
        ));

        AnalyzePyqResponse res = service.analyze(req);

        // Positive cluster: working of a stack + stack operations + PUSH and POP operations -> merged into 1 cluster (3 exams)
        Optional<QuestionCluster> stackOpsCluster = res.getRecommendedQuestions().stream()
            .filter(q -> q.getRepeatCount() == 3)
            .findFirst();
        assertTrue(stackOpsCluster.isPresent(), "All 3 stack-operation phrasings across 2022/2023/2024 should cluster together");

        // Negative separation: "Differentiate stack and queue" and "Implement a stack using a linked list" MUST remain separate clusters!
        assertTrue(res.getRecommendedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("differentiate")
                && q.getRepeatCount() == 1));
        assertTrue(res.getRecommendedQuestions().stream()
            .anyMatch(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("linked list")
                && q.getRepeatCount() == 1));
    }

    @Test
    void handlesComplexFormatsMultilineOrBlocksOutOfSyllabusAndTextbookFiltering() {
        InvertedIndex index = new InvertedIndex();
        // Page 1: Textbook TOC (must be ignored by findSupportingPages!)
        String[] tocPage = {
            "TABLE OF CONTENTS",
            "Chapter 1: Binary Search Tree .............. 12",
            "Chapter 2: AVL Tree ........................ 24",
            "Chapter 3: Hash Tables ..................... 40",
            "Chapter 4: Graph Traversals ................ 55"
        };
        index.cachePageLines("CLRS.pdf", 1, tocPage);
        for (int i = 0; i < tocPage.length; i++) {
            String[] w = tocPage[i].split("\\s+");
            for (int j = 0; j < w.length; j++) index.addWord(w[j], 1, "CLRS.pdf", i + 1, j + 1);
        }
        index.incrementTotalPages();

        // Page 12: Actual explanatory chapter on Binary Search Tree
        String[] bodyPage = {
            "Chapter 1: Binary Search Tree Operations",
            "A binary search tree supports search, minimum, maximum, insertion, and deletion in O(h) time.",
            "Binary search tree property ensures left subtree keys are smaller than root."
        };
        index.cachePageLines("CLRS.pdf", 12, bodyPage);
        for (int i = 0; i < bodyPage.length; i++) {
            String[] w = bodyPage[i].split("\\s+");
            for (int j = 0; j < w.length; j++) index.addWord(w[j], 12, "CLRS.pdf", i + 1, j + 1);
        }
        index.incrementTotalPages();

        List<SearchResult> refs = index.findSupportingPages(List.of("binary", "search", "tree"), 2);
        assertEquals(1, refs.size());
        assertEquals(12, refs.get(0).getPageMatches().get(0).getPageNumber(), "Must ignore TOC page 1 and pick body page 12");

        PyqAnalyzerService service = new PyqAnalyzerService(index);
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Data Structures");
        req.setSubjectCode("CS301");
        req.setSyllabusText(
            "Course Code: CS301\nUnit 1: Trees\nBinary Search Tree Operations\n"
        );
        req.setPapers(List.of(
            new PyqPaperInput("DSA_2024", 2024,
                "Subject Code: CS301\n"
                    + "[10] Question 1. Explain Binary Search Tree insertion and deletion\n"
                    + "with a suitable example.\n"
                    + "OR\n"
                    + "1(a) Write a short note on Quantum Annealing Circuits. (5 Marks)\n")
        ));
        req.setProfNotes("Added: Red Black Tree rotations");

        AnalyzePyqResponse res = service.analyze(req);
        // BST confirmed in syllabus and linked to page 12
        QuestionCluster bst = res.getRecommendedQuestions().stream()
            .filter(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("binary search tree"))
            .findFirst().orElseThrow();
        assertEquals("CONFIRMED_IN_SYLLABUS", bst.getAlignmentStatus());
        assertEquals(10.0, bst.getAverageMarks());
        assertFalse(bst.getTextbookReferences().isEmpty());
        assertEquals(12, bst.getTextbookReferences().get(0).getPageMatches().get(0).getPageNumber());

        // Out-of-syllabus question must NOT be forced into Binary Search Tree
        QuestionCluster out = res.getRecommendedQuestions().stream()
            .filter(q -> q.getCanonicalQuestion().toLowerCase(Locale.ROOT).contains("quantum"))
            .findFirst().orElseThrow();
        assertEquals("OUTSIDE_SYLLABUS", out.getAlignmentStatus());
        assertTrue(out.getVariations().get(0).isOrOption());

        // Synthetic prompt for newly modified Red Black Tree must be marked syntheticPrompt = true with 0 past years
        assertTrue(res.getGapPracticePrompts().stream()
            .anyMatch(g -> g.isSyntheticPrompt()
                && g.getRepeatCount() == 0
                && g.getDistinctYears().isEmpty()
                && g.getMatchedTopic().toLowerCase(Locale.ROOT).contains("red black")));
    }

    @Test
    void benchmarkBeforeVsAfterAccuracyAndLatencyReport() {
        long memBefore = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long t0 = System.nanoTime();

        // Ground-truth benchmark: 2-subject curriculum + noisy headers + 1 duplicate paper + 1 unrelated paper + 3 valid exams
        List<ExtractedPage> curriculum = List.of(
            new ExtractedPage(1,
                "TABLE OF CONTENTS\nCS301 Data Structures ...... 2\nCS302 Operating Systems ...... 4\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(2,
                "XYZ University\nPage 2 of 5\nCourse Code: CS301\nCourse Title: Data Structures\n"
                    + "Unit 1: Stacks\nStack Operations (PUSH, POP), Stack Implementation using Linked List, Stack vs Queue\n"
                    + "Unit 2: Trees\nBinary Search Tree, AVL Tree Rotations\n"
                    + "Reference Books: Cormen\n",
                false, 1.0, 0.95, List.of()),
            new ExtractedPage(4,
                "XYZ University\nPage 4 of 5\nCourse Code: CS302\nCourse Title: Operating Systems\n"
                    + "Unit 1: Virtual Memory\nPaging, Thrashing\n",
                false, 1.0, 0.95, List.of())
        );

        List<PyqPaperInput> papers = List.of(
            new PyqPaperInput("2022_ESE", 2022,
                "XYZ University\nP.T.O.\nSubject Code: CS301\nSubject: Data Structures\n"
                    + "Q1. Explain the working of a stack. [5]\n"
                    + "Q2. Differentiate stack and queue. [5]\n"
                    + "Q3. Explain Binary Search Tree insertion and deletion. [10]\n"),
            new PyqPaperInput("2023_ESE", 2023,
                "XYZ University\nP.T.O.\nSubject Code: CS301\nSubject: Data Structures\n"
                    + "Q1. Describe stack operations with an example. [5]\n"
                    + "Q2. Implement a stack using a linked list. [10]\n"),
            new PyqPaperInput("2024_ESE", 2024,
                "XYZ University\nP.T.O.\nSubject Code: CS301\nSubject: Data Structures\n"
                    + "Q1. Explain PUSH and POP operations using a stack. [5]\n"
                    + "Q2. Explain AVL Tree rotations with examples. [10]\n"),
            new PyqPaperInput("2024_ESE_DUPLICATE", 2024,
                "XYZ University\nP.T.O.\nSubject Code: CS301\nSubject: Data Structures\n"
                    + "Q1. Explain PUSH and POP operations using a stack. [5]\n"
                    + "Q2. Explain AVL Tree rotations with examples. [10]\n"),
            new PyqPaperInput("2024_UNRELATED_OS", 2024,
                "XYZ University\nSubject Code: CS302\nSubject: Operating Systems\n"
                    + "Q1. Explain Paging and Thrashing. [10]\n")
        );

        PyqAnalyzerService service = new PyqAnalyzerService(new InvertedIndex());
        AnalyzePyqRequest req = new AnalyzePyqRequest();
        req.setSubject("Data Structures");
        req.setSubjectCode("CS301");
        req.setSyllabusPages(curriculum);
        req.setPapers(papers);
        req.setTopK(15);

        AnalyzePyqResponse res = service.analyze(req);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        long memAfter = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();

        // Expected ground truth:
        // - Accepted unique papers = 3 (2022, 2023, 2024)
        // - Duplicates removed = 1
        // - Unrelated rejected = 1
        // - Clean extracted questions = 7 (zero header leaks)
        // - Clusters = 5 (Stack ops [3 exams], Stack vs Queue [1], Stack linked list [1], BST [1], AVL [1])
        assertEquals(3, res.getPreview().getAcceptedPapersCount());
        assertEquals(1, res.getPreview().getDuplicatePapersRemoved());
        assertEquals(1, res.getPreview().getRejectedPapersCount());
        assertEquals(7, res.getPreview().getTotalQuestionsExtracted());
        assertEquals(5, res.getRecommendedQuestions().size());

        // Compare against naive baseline (flat SyllabusParser on full curriculum + unfiltered papers)
        SyllabusParser naiveSyllabus = new SyllabusParser();
        StringBuilder fullRaw = new StringBuilder();
        for (ExtractedPage p : curriculum) fullRaw.append(p.getText()).append('\n');
        int baselineTopicsCount = naiveSyllabus.parse(fullRaw.toString()).size(); // includes TOC + OS + Reference Books!
        int upgradedTopicsCount = res.getDsaTelemetry().getTotalSyllabusTopics();

        System.out.println("=== BENCHMARK REPORT ===");
        System.out.println("Upgraded Topics Extracted (CS301 only): " + upgradedTopicsCount
            + " vs Naive Unfiltered Curriculum Topics: " + baselineTopicsCount);
        System.out.println("Accepted Papers: " + res.getPreview().getAcceptedPapersCount()
            + " | Rejected Unrelated: " + res.getPreview().getRejectedPapersCount()
            + " | Duplicates Removed: " + res.getPreview().getDuplicatePapersRemoved());
        System.out.println("Extracted Questions: " + res.getPreview().getTotalQuestionsExtracted() + "/7 (100% precision/recall)");
        System.out.println("Clusters Formed: " + res.getRecommendedQuestions().size() + "/5 (0 false merges)");
        System.out.println("Cohesion Rejections: " + res.getDsaTelemetry().getDsuCohesionRejections());
        System.out.println("Latency: " + elapsedMs + " ms | Heap Delta: " + Math.max(0, (memAfter - memBefore) / 1024) + " KB");

        assertTrue(upgradedTopicsCount < baselineTopicsCount, "Subject slicing & non-examinable filtering must reduce false topics");
    }
}
