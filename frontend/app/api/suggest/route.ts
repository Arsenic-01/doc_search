const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function GET(request: Request) {
  const { searchParams } = new URL(request.url);
  const prefix = searchParams.get("prefix") || "";
  const limit = searchParams.get("limit") || "6";

  if (prefix.trim().length < 2) {
    return Response.json([]);
  }

  try {
    const response = await fetch(
      `${BACKEND_URL}/suggest?prefix=${encodeURIComponent(prefix)}&limit=${encodeURIComponent(limit)}`,
      { cache: "no-store" },
    );
    if (!response.ok) return Response.json([]);
    const data = await response.json();
    return Response.json(data);
  } catch {
    return Response.json([]);
  }
}
