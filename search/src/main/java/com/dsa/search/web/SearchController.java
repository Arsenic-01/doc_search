package com.dsa.search.web;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.core.InvertedIndex.IndexTelemetry;
import com.dsa.search.core.SearchResult;
import com.dsa.search.core.ds.Trie.WordSuggestion;
import com.dsa.search.pyq.PyqAnalyzerService;
import com.dsa.search.pyq.PyqModels.AnalysisPreview;
import com.dsa.search.pyq.PyqModels.AnalyzePyqRequest;
import com.dsa.search.pyq.PyqModels.AnalyzePyqResponse;
import com.dsa.search.pyq.PyqModels.DiscoverSubjectsRequest;
import com.dsa.search.pyq.PyqModels.DiscoverSubjectsResponse;
import com.dsa.search.service.DocumentService;
import com.dsa.search.service.ExtractedPage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class SearchController {

    private final InvertedIndex invertedIndex;
    private final DocumentService documentService;
    private final PyqAnalyzerService pyqAnalyzerService;

    public SearchController(
        InvertedIndex invertedIndex,
        DocumentService documentService,
        PyqAnalyzerService pyqAnalyzerService
    ) {
        this.invertedIndex = invertedIndex;
        this.documentService = documentService;
        this.pyqAnalyzerService = pyqAnalyzerService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
            "status", "ok",
            "message", "Indexly Search & PYQ Engine is running",
            "telemetry", invertedIndex.getTelemetry()
        );
    }

    @PostMapping("/upload")
    public ResponseEntity<Map<String, Object>> uploadPdf(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "forceOcr", defaultValue = "false") boolean forceOcr
    ) {
        return ResponseEntity.ok(documentService.processPdf(file, forceOcr));
    }

    @PostMapping("/extract-pdf")
    public ResponseEntity<Map<String, Object>> extractPdfText(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "forceOcr", defaultValue = "false") boolean forceOcr
    ) {
        return ResponseEntity.ok(documentService.extractTextFromPdf(file, forceOcr));
    }

    @GetMapping("/search")
    public ResponseEntity<List<SearchResult>> search(@RequestParam("q") String query) {
        return ResponseEntity.ok(invertedIndex.search(query));
    }

    @GetMapping("/suggest")
    public ResponseEntity<List<WordSuggestion>> suggest(
        @RequestParam("prefix") String prefix,
        @RequestParam(value = "limit", defaultValue = "8") int limit
    ) {
        int clamped = Math.max(1, Math.min(20, limit));
        return ResponseEntity.ok(invertedIndex.suggestWords(prefix, clamped));
    }

    @GetMapping("/telemetry")
    public ResponseEntity<IndexTelemetry> telemetry() {
        return ResponseEntity.ok(invertedIndex.getTelemetry());
    }

    @GetMapping("/documents")
    public ResponseEntity<Map<String, Integer>> listDocuments() {
        return ResponseEntity.ok(invertedIndex.listDocuments());
    }

    @DeleteMapping("/documents")
    public ResponseEntity<Map<String, Object>> deleteDocument(@RequestParam("title") String title) {
        boolean deleted = documentService.deleteDocument(title);
        return ResponseEntity.ok(Map.of("deleted", deleted, "title", title));
    }

    @PostMapping("/pyq/discover-subjects")
    public ResponseEntity<DiscoverSubjectsResponse> discoverSubjects(@RequestBody DiscoverSubjectsRequest request) {
        return ResponseEntity.ok(pyqAnalyzerService.discoverSubjects(request));
    }

    @PostMapping("/pyq/discover-subjects-pdf")
    public ResponseEntity<DiscoverSubjectsResponse> discoverSubjectsFromPdf(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "forceOcr", defaultValue = "false") boolean forceOcr
    ) throws Exception {
        List<ExtractedPage> pages = documentService.extractStructuredPages(file.getBytes(), forceOcr);
        return ResponseEntity.ok(pyqAnalyzerService.discoverSubjectsFromPages(pages));
    }

    @PostMapping("/pyq/preview")
    public ResponseEntity<AnalysisPreview> previewPyqs(@RequestBody AnalyzePyqRequest request) {
        return ResponseEntity.ok(pyqAnalyzerService.preview(request));
    }

    @PostMapping("/pyq/analyze")
    public ResponseEntity<AnalyzePyqResponse> analyzePyqs(@RequestBody AnalyzePyqRequest request) {
        return ResponseEntity.ok(pyqAnalyzerService.analyze(request));
    }
}
