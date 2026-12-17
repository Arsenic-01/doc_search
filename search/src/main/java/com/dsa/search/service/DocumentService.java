package com.dsa.search.service;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.pyq.PyqAnalyzerProperties;
import com.dsa.search.repository.DocumentRepository;
import com.dsa.search.service.PdfOcrService.OcrExtractionResult;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class DocumentService {

    private final InvertedIndex invertedIndex;
    private final DocumentRepository repository;
    private final PdfOcrService pdfOcrService;
    private final PyqAnalyzerProperties properties;

    public DocumentService(
        InvertedIndex invertedIndex,
        DocumentRepository repository,
        PdfOcrService pdfOcrService
    ) {
        this(invertedIndex, repository, pdfOcrService, new PyqAnalyzerProperties());
    }

    @Autowired
    public DocumentService(
        InvertedIndex invertedIndex,
        DocumentRepository repository,
        PdfOcrService pdfOcrService,
        PyqAnalyzerProperties properties
    ) {
        this.invertedIndex = invertedIndex;
        this.repository = repository;
        this.pdfOcrService = pdfOcrService;
        this.properties = properties;
    }

    public Map<String, Object> processPdf(MultipartFile file) {
        return processPdf(file, false);
    }

    public Map<String, Object> processPdf(MultipartFile file, boolean forceOcr) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded PDF file is empty.");
        }

        try {
            byte[] fileBytes = file.getBytes();
            String rawFilename = file.getOriginalFilename();
            String docName = (rawFilename == null || rawFilename.isBlank()) ? "uploaded.pdf" : rawFilename.trim();

            try (PDDocument document = Loader.loadPDF(fileBytes)) {
                repository.deleteDocumentByTitle(docName);
                invertedIndex.removeDocument(docName);

                long documentId = repository.saveDocument(docName);

                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setSortByPosition(true);
                PDFRenderer renderer = new PDFRenderer(document);
                int totalPages = document.getNumberOfPages();
                List<Integer> ocrPages = new ArrayList<>();
                List<Integer> lowConfidencePages = new ArrayList<>();

                for (int i = 1; i <= totalPages; i++) {
                    stripper.setStartPage(i);
                    stripper.setEndPage(i);

                    String pageText = stripper.getText(document);
                    double nativeQuality = PdfOcrService.evaluateTextQuality(pageText, 1.0);
                    double pageQuality = nativeQuality;

                    if (forceOcr || needsOcr(pageText, nativeQuality)) {
                        BufferedImage pageImage = renderer.renderImageWithDPI(
                            i - 1, properties.getOcrRenderDpi(), ImageType.RGB
                        );
                        OcrExtractionResult ocrRes = pdfOcrService.recognizeImageDetailed(pageImage);
                        if (!ocrRes.getText().isBlank()
                            && (forceOcr || ocrRes.getText().length() > cleanAlnumLength(pageText) || nativeQuality < 0.45)) {
                            pageText = ocrRes.getText();
                            pageQuality = ocrRes.getQualityScore();
                            ocrPages.add(i);
                        }
                    }

                    if (pageQuality < properties.getMinOcrQualityScore()) {
                        lowConfidencePages.add(i);
                    }

                    repository.savePage(documentId, i, pageText);

                    String[] lines = pageText.split("\\r?\\n");
                    invertedIndex.cachePageLines(docName, i, lines);

                    for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
                        String[] words = lines[lineIdx].split("\\s+");
                        for (int wordIdx = 0; wordIdx < words.length; wordIdx++) {
                            invertedIndex.addWord(words[wordIdx], i, docName, lineIdx + 1, wordIdx + 1);
                        }
                    }
                    invertedIndex.incrementTotalPages();
                }

                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("filename", docName);
                summary.put("pageCount", totalPages);
                summary.put("ocrPagesUsed", ocrPages);
                summary.put("lowConfidencePages", lowConfidencePages);
                summary.put("ocrEngine", ocrPages.isEmpty() ? "Native PDFBox" : PdfOcrService.ENGINE_NAME);
                summary.put("message", ocrPages.isEmpty()
                    ? "File processed and indexed successfully!"
                    : "File indexed with OCR on " + ocrPages.size() + " scanned page(s)!");
                return summary;
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to read PDF file: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new RuntimeException("Unexpected error during processing: " + e.getMessage(), e);
        }
    }

    public Map<String, Object> extractTextFromPdf(MultipartFile file) {
        return extractTextFromPdf(file, false);
    }

    public List<ExtractedPage> extractStructuredPages(byte[] fileBytes, boolean forceOcr) {
        if (fileBytes == null || fileBytes.length == 0) {
            return List.of();
        }
        try (PDDocument document = Loader.loadPDF(fileBytes)) {
            LayoutAwarePdfStripper stripper = new LayoutAwarePdfStripper();
            PDFRenderer renderer = new PDFRenderer(document);

            int pageCount = document.getNumberOfPages();
            List<ExtractedPage> pages = new ArrayList<>(pageCount);
            for (int i = 1; i <= pageCount; i++) {
                LayoutAwarePdfStripper.PageGeometry geom = stripper.extractPageGeometry(document, i);
                String nativeText = geom.getText();
                double nativeQuality = PdfOcrService.evaluateTextQuality(nativeText, 1.0);

                String finalText = nativeText != null ? nativeText.trim() : "";
                boolean ocrUsed = false;
                double ocrConfidence = 1.0;
                double finalQuality = nativeQuality;
                List<String> pageWarnings = new ArrayList<>();
                List<ExtractedPage.PageBlock> finalBlocks = geom.getBlocks();

                if (forceOcr || needsOcr(nativeText, nativeQuality)) {
                    BufferedImage pageImage = renderer.renderImageWithDPI(
                        i - 1, properties.getOcrRenderDpi(), ImageType.RGB
                    );
                    OcrExtractionResult ocrRes = pdfOcrService.recognizeImageDetailed(pageImage);
                    if (!ocrRes.getText().isBlank()
                        && (forceOcr || ocrRes.getText().length() > cleanAlnumLength(nativeText) || nativeQuality < 0.45)) {
                        finalText = ocrRes.getText();
                        ocrUsed = true;
                        ocrConfidence = ocrRes.getAverageConfidence();
                        finalQuality = ocrRes.getQualityScore();
                        pageWarnings.addAll(ocrRes.getWarnings());
                        if (!ocrRes.getBlocks().isEmpty()) {
                            finalBlocks = ocrRes.getBlocks();
                        }
                    }
                }

                if (finalQuality < properties.getMinOcrQualityScore()) {
                    String w = "Page " + i + " extraction quality is low (" + Math.round(finalQuality * 100) + "%); manual review recommended.";
                    if (!pageWarnings.contains(w)) pageWarnings.add(w);
                }

                ExtractedPage page = new ExtractedPage(
                    i, finalText, ocrUsed, round2(ocrConfidence), round2(finalQuality), pageWarnings
                );
                page.setPrintedPageNumber(geom.getPrintedPageNumber());
                page.setPageWidth(geom.getPageWidth());
                page.setPageHeight(geom.getPageHeight());
                page.setBlocks(finalBlocks);
                pages.add(page);
            }
            return pages;
        } catch (IOException e) {
            throw new RuntimeException("Failed to extract structured PDF pages: " + e.getMessage(), e);
        }
    }

    public Map<String, Object> extractTextFromPdf(MultipartFile file, boolean forceOcr) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }

        try {
            byte[] fileBytes = file.getBytes();
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
            String lower = filename.toLowerCase(Locale.ROOT);

            if (isImageFile(lower, file.getContentType())) {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(fileBytes));
                if (img == null) {
                    throw new IllegalArgumentException("Unsupported or corrupted image file: " + filename);
                }
                OcrExtractionResult ocrRes = pdfOcrService.recognizeImageDetailed(img);
                ExtractedPage page = new ExtractedPage(
                    1,
                    ocrRes.getText(),
                    true,
                    ocrRes.getAverageConfidence(),
                    ocrRes.getQualityScore(),
                    ocrRes.getWarnings()
                );
                page.setPageWidth(img.getWidth());
                page.setPageHeight(img.getHeight());
                page.setBlocks(ocrRes.getBlocks());
                List<Integer> lowConf = ocrRes.getQualityScore() < properties.getMinOcrQualityScore()
                    ? List.of(1) : List.of();

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("filename", filename);
                result.put("pageCount", 1);
                result.put("ocrPagesUsed", List.of(1));
                result.put("lowConfidencePages", lowConf);
                result.put("warnings", ocrRes.getWarnings());
                result.put("ocrEngine", PdfOcrService.ENGINE_NAME);
                result.put("pages", List.of(page));
                result.put("text", ocrRes.getText());
                return result;
            }

            List<ExtractedPage> pages = extractStructuredPages(fileBytes, forceOcr);
            List<Integer> ocrPages = new ArrayList<>();
            List<Integer> lowConfidencePages = new ArrayList<>();
            List<String> allWarnings = new ArrayList<>();
            StringBuilder combined = new StringBuilder();

            for (ExtractedPage page : pages) {
                if (page.isOcrUsed()) ocrPages.add(page.getPageNumber());
                if (page.getTextQualityScore() < properties.getMinOcrQualityScore()) {
                    lowConfidencePages.add(page.getPageNumber());
                }
                if (page.getWarnings() != null) allWarnings.addAll(page.getWarnings());
                if (page.getText() != null && !page.getText().isBlank()) {
                    if (combined.length() > 0) combined.append("\n\n");
                    combined.append(page.getText());
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("filename", filename);
            result.put("pageCount", pages.size());
            result.put("ocrPagesUsed", ocrPages);
            result.put("lowConfidencePages", lowConfidencePages);
            result.put("warnings", allWarnings);
            result.put("ocrEngine", ocrPages.isEmpty() ? "Native PDFBox" : PdfOcrService.ENGINE_NAME);
            result.put("pages", pages);
            result.put("text", combined.toString().trim());
            return result;
        } catch (IOException e) {
            throw new RuntimeException("Failed to extract text: " + e.getMessage(), e);
        }
    }

    public boolean deleteDocument(String title) {
        int rows = repository.deleteDocumentByTitle(title);
        boolean removedFromRam = invertedIndex.removeDocument(title);
        return rows > 0 || removedFromRam;
    }

    private boolean isImageFile(String lowerFilename, String contentType) {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        return lowerFilename.endsWith(".png")
            || lowerFilename.endsWith(".jpg")
            || lowerFilename.endsWith(".jpeg")
            || lowerFilename.endsWith(".webp")
            || lowerFilename.endsWith(".bmp");
    }

    private boolean needsOcr(String nativeText, double nativeQuality) {
        if (nativeText == null || nativeText.isBlank()) {
            return true;
        }
        int alnumCount = cleanAlnumLength(nativeText);
        if (alnumCount < properties.getMinNativeAlnumPerPage()) {
            return true;
        }
        return nativeQuality < 0.45;
    }

    private int cleanAlnumLength(String s) {
        if (s == null) return 0;
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) count++;
        }
        return count;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
