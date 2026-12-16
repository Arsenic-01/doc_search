package com.dsa.search.service;

import com.dsa.search.core.InvertedIndex;
import com.dsa.search.repository.DocumentRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class IndexLoader {

    private final InvertedIndex invertedIndex;
    private final DocumentRepository repository;

    public IndexLoader(InvertedIndex invertedIndex, DocumentRepository repository) {
        this.invertedIndex = invertedIndex;
        this.repository = repository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void buildIndexOnStartup() {
        System.out.println("Bootstrapping In-Memory Index from database...");
        invertedIndex.clear();

        List<Map<String, Object>> pages = repository.getAllPagesWithTitles();

        for (Map<String, Object> row : pages) {
            String title = (String) row.get("title");
            Number pageNumObj = (Number) row.get("page_number");
            String content = (String) row.get("content");
            if (title == null || pageNumObj == null || content == null) continue;

            int pageNumber = pageNumObj.intValue();
            String[] lines = content.split("\\r?\\n");
            invertedIndex.cachePageLines(title, pageNumber, lines);
            for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
                String[] words = lines[lineIdx].split("\\s+");
                for (int wordIdx = 0; wordIdx < words.length; wordIdx++) {
                    invertedIndex.addWord(words[wordIdx], pageNumber, title, lineIdx + 1, wordIdx + 1);
                }
            }
            invertedIndex.incrementTotalPages();
        }
        System.out.println("Index ready! Pages indexed: " + invertedIndex.getTelemetry().getTotalPagesIndexed());
    }
}
