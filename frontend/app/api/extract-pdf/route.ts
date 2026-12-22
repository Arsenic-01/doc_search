const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function POST(request: Request) {
  try {
    const { searchParams } = new URL(request.url);
    const forceOcr = searchParams.get("forceOcr") === "true";
    const formData = await request.formData();
    const response = await fetch(
      `${BACKEND_URL}/extract-pdf?forceOcr=${forceOcr ? "true" : "false"}`,
      {
        method: "POST",
        body: formData,
      },
    );

    const text = await response.text();
    if (!response.ok) {
      return Response.json(
        { error: text || "Failed to extract PDF text" },
        { status: response.status },
      );
    }
    return new Response(text, {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  } catch {
    return Response.json(
      { error: "Cannot reach Spring Boot backend on port 8080." },
      { status: 502 },
    );
  }
}
