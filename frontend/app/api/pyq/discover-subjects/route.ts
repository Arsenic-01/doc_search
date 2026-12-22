const BACKEND_URL = process.env.BACKEND_URL || "http://localhost:8080/api";

export async function POST(request: Request) {
  try {
    const payload = await request.text();
    const response = await fetch(`${BACKEND_URL}/pyq/discover-subjects`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: payload,
      cache: "no-store",
    });

    const text = await response.text();
    if (!response.ok) {
      return Response.json(
        { error: text || "Subject catalog discovery failed" },
        { status: response.status },
      );
    }
    return new Response(text, {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  } catch {
    return Response.json(
      { error: "Cannot reach Spring Boot backend. Ensure Java server is running." },
      { status: 502 },
    );
  }
}
