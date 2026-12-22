"use server";

import type { SearchResultItem } from "@/lib/types";

export type { LineSnippet, PageMatch, SearchResultItem } from "@/lib/types";

export interface ActionResponse<T = unknown> {
  success: boolean;
  message?: string;
  data?: T;
  tookMs?: number;
}

const SPRING_BOOT_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function uploadDocument(
  formData: FormData,
): Promise<ActionResponse> {
  try {
    const file = formData.get("file") as File | null;
    if (!file) return { success: false, message: "No file provided." };

    if (
      file.type !== "application/pdf" &&
      !file.name.toLowerCase().endsWith(".pdf")
    ) {
      return {
        success: false,
        message: "Invalid file type. Only PDFs are allowed.",
      };
    }

    const MAX_SIZE = 50 * 1024 * 1024;
    if (file.size > MAX_SIZE) {
      return {
        success: false,
        message: "File is too large. Maximum size is 50MB.",
      };
    }

    const forceOcr = formData.get("forceOcr") === "true";
    const response = await fetch(
      `${SPRING_BOOT_URL}/upload?forceOcr=${forceOcr ? "true" : "false"}`,
      {
        method: "POST",
        body: formData,
      },
    );

    if (!response.ok) {
      const errorText = await response.text();
      return {
        success: false,
        message: `Backend rejected file: ${errorText || response.statusText}`,
      };
    }

    const contentType = response.headers.get("content-type") || "";
    if (contentType.includes("application/json")) {
      const payload = (await response.json()) as {
        message?: string;
        ocrPagesUsed?: number[];
        ocrEngine?: string;
      };
      return {
        success: true,
        message:
          payload.message || "File successfully indexed in RAM and Database.",
      };
    }

    return {
      success: true,
      message: "File successfully indexed in RAM and Database.",
    };
  } catch {
    return {
      success: false,
      message: "Backend connection failed. Is Spring Boot running?",
    };
  }
}

export async function searchIndex(
  query: string,
): Promise<ActionResponse<SearchResultItem[]>> {
  try {
    const cleanQuery = query.trim().slice(0, 140);
    if (!cleanQuery) {
      return { success: false, message: "Query cannot be empty." };
    }

    const start = performance.now();
    const response = await fetch(
      `${SPRING_BOOT_URL}/search?q=${encodeURIComponent(cleanQuery)}`,
      {
        method: "GET",
        headers: { Accept: "application/json" },
        cache: "no-store",
      },
    );

    if (!response.ok) {
      return { success: false, message: "Backend search failed." };
    }

    const data: unknown = await response.json();
    const tookMs = Math.max(1, Math.round(performance.now() - start));

    const formattedResults: SearchResultItem[] = Array.isArray(data)
      ? data.map((item) => {
          const row = item as Partial<SearchResultItem>;
          return {
            rank: row.rank ?? 0,
            documentName: row.documentName ?? "",
            pageMatches: Array.isArray(row.pageMatches) ? row.pageMatches : [],
            score: row.score ?? 0,
            suggestion: row.suggestion ?? null,
          };
        })
      : [];

    return { success: true, data: formattedResults, tookMs };
  } catch {
    return {
      success: false,
      message: "Failed to connect to the search engine.",
    };
  }
}
