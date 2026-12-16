package com.dsa.search.service;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.repository.DocumentRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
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

    private static final float OCR_RENDER_DPI = 300f;

    private final InvertedIndex invertedIndex;
    private final DocumentRepository repository;
    private final PdfOcrService pdfOcrService;

    public DocumentService(
        InvertedIndex invertedIndex,
        DocumentRepository repository,
        PdfOcrService pdfOcrService
    ) {
        this.invertedIndex = invertedIndex;
        this.repository = repository;
        this.pdfOcrService = pdfOcrService;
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

                for (int i = 1; i <= totalPages; i++) {
                    stripper.setStartPage(i);
                    stripper.setEndPage(i);

                    String pageText = stripper.getText(document);
                    if (forceOcr || needsOcr(pageText)) {
                        BufferedImage pageImage = renderer.renderImageWithDPI(i - 1, OCR_RENDER_DPI, ImageType.RGB);
                        String ocrText = pdfOcrService.recognizeImage(pageImage);
                        if (!ocrText.isBlank() && (forceOcr || ocrText.length() > cleanAlnumLength(pageText))) {
                            pageText = ocrText;
                            ocrPages.add(i);
                        }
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

    public Map<String, Object> extractTextFromPdf(MultipartFile file, boolean forceOcr) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }

        try {
            byte[] fileBytes = file.getBytes();
            String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
            String lower = filename.toLowerCase(Locale.ROOT);

            // Direct image OCR support for photos/screenshots of syllabi or question papers
            if (isImageFile(lower, file.getContentType())) {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(fileBytes));
                if (img == null) {
                    throw new IllegalArgumentException("Unsupported or corrupted image file: " + filename);
                }
                String ocrText = pdfOcrService.recognizeImage(img);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("filename", filename);
                result.put("pageCount", 1);
                result.put("ocrPagesUsed", List.of(1));
                result.put("ocrEngine", PdfOcrService.ENGINE_NAME);
                result.put("text", ocrText);
                return result;
            }

            try (PDDocument document = Loader.loadPDF(fileBytes)) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setSortByPosition(true);
                PDFRenderer renderer = new PDFRenderer(document);

                int pages = document.getNumberOfPages();
                List<Integer> ocrPages = new ArrayList<>();
                StringBuilder combined = new StringBuilder();

                for (int i = 1; i <= pages; i++) {
                    stripper.setStartPage(i);
                    stripper.setEndPage(i);
                    String pageText = stripper.getText(document);

                    if (forceOcr || needsOcr(pageText)) {
                        BufferedImage pageImage = renderer.renderImageWithDPI(i - 1, OCR_RENDER_DPI, ImageType.RGB);
                        String ocrText = pdfOcrService.recognizeImage(pageImage);
                        if (!ocrText.isBlank() && (forceOcr || ocrText.length() > cleanAlnumLength(pageText))) {
                            pageText = ocrText;
                            ocrPages.add(i);
                        }
                    }

                    if (pageText != null && !pageText.isBlank()) {
                        if (combined.length() > 0) combined.append("\n\n");
                        combined.append(pageText.trim());
                    }
                }

                Map<String, Object> result = new LinkedHashMap<>();
                result.put("filename", filename);
                result.put("pageCount", pages);
                result.put("ocrPagesUsed", ocrPages);
                result.put("ocrEngine", ocrPages.isEmpty() ? "Native PDFBox" : PdfOcrService.ENGINE_NAME);
                result.put("text", combined.toString().trim());
                return result;
            }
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

    private boolean needsOcr(String nativeText) {
        if (nativeText == null || nativeText.isBlank()) {
            return true;
        }
        int alnumCount = cleanAlnumLength(nativeText);
        if (alnumCount < 35) {
            return true;
        }
        // Detect broken font encodings / replacement characters
        int garbled = 0;
        for (int i = 0; i < nativeText.length(); i++) {
            char ch = nativeText.charAt(i);
            if (ch == '\uFFFD' || (ch < 32 && ch != '\n' && ch != '\r' && ch != '\t')) {
                garbled++;
            }
        }
        return garbled > nativeText.length() * 0.15;
    }

    private int cleanAlnumLength(String s) {
        if (s == null) return 0;
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetterOrDigit(s.charAt(i))) count++;
        }
        return count;
    }
}
