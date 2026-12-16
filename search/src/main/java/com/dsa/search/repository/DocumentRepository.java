package com.dsa.search.repository;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class DocumentRepository {

    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong fallbackDocId = new AtomicLong(1L);
    private volatile boolean dbAvailable = true;

    public DocumentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void ensureSchema() {
        try {
            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS documents ("
                    + "id SERIAL PRIMARY KEY, "
                    + "title TEXT NOT NULL, "
                    + "uploaded_at TIMESTAMP DEFAULT now()"
                    + ")"
            );
            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS pages ("
                    + "id SERIAL PRIMARY KEY, "
                    + "document_id INT REFERENCES documents(id) ON DELETE CASCADE, "
                    + "page_number INT NOT NULL, "
                    + "content TEXT NOT NULL"
                    + ")"
            );
            dbAvailable = true;
        } catch (RuntimeException ex) {
            dbAvailable = false;
            String msg = (ex instanceof DataAccessException dae)
                ? dae.getMostSpecificCause().getMessage()
                : ex.getMessage();
            System.err.println("Database unavailable (" + msg + "). Running in RAM-only mode.");
        }
    }

    public long saveDocument(String title) {
        if (!dbAvailable) {
            return fallbackDocId.getAndIncrement();
        }
        try {
            String sql = "INSERT INTO documents (title) VALUES (?) RETURNING id";
            Long id = jdbcTemplate.queryForObject(sql, Long.class, title);
            return id != null ? id : fallbackDocId.getAndIncrement();
        } catch (DataAccessException ex) {
            dbAvailable = false;
            return fallbackDocId.getAndIncrement();
        }
    }

    public void savePage(long documentId, int pageNumber, String content) {
        if (!dbAvailable) return;
        try {
            String sql = "INSERT INTO pages (document_id, page_number, content) VALUES (?, ?, ?)";
            jdbcTemplate.update(sql, documentId, pageNumber, content);
        } catch (DataAccessException ex) {
            dbAvailable = false;
        }
    }

    public int deleteDocumentByTitle(String title) {
        if (!dbAvailable) return 0;
        try {
            String sql = "DELETE FROM documents WHERE title = ?";
            return jdbcTemplate.update(sql, title);
        } catch (DataAccessException ex) {
            dbAvailable = false;
            return 0;
        }
    }

    public List<Map<String, Object>> getAllPagesWithTitles() {
        ensureSchema();
        if (!dbAvailable) {
            return List.of();
        }
        try {
            String sql = "SELECT d.title, p.page_number, p.content "
                + "FROM pages p JOIN documents d ON p.document_id = d.id "
                + "ORDER BY d.id ASC, p.page_number ASC";
            return jdbcTemplate.queryForList(sql);
        } catch (DataAccessException ex) {
            dbAvailable = false;
            return List.of();
        }
    }

    public boolean isDbAvailable() {
        return dbAvailable;
    }
}
