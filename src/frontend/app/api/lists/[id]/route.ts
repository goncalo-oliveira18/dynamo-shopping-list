const BACKEND_URL = process.env.NEXT_PUBLIC_CRDT_SERVER?.trim() || "http://localhost:5001"

async function proxyRequest(method: string, id: string, body?: string) {
  const targetUrl = `${BACKEND_URL}/${method === "GET" ? "get" : "put"}?key=${encodeURIComponent(id)}`
  try {
    const backendResponse = await fetch(targetUrl, {
      method,
      headers: { "Content-Type": "application/json" },
      body: body ?? undefined,
      cache: "no-store",
    })

    const responseBody = await backendResponse.text()
    return new Response(responseBody, {
      status: backendResponse.status,
      headers: { "Content-Type": "application/json" },
    })
  } catch (error) {
    console.warn(`Backend ${method} failed for ${id}`, error)
    return new Response("{}", {
      status: method === "GET" ? 200 : 202,
      headers: { "Content-Type": "application/json" },
    })
  }
}

export async function GET(_: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  return proxyRequest("GET", id)
}

export async function PUT(request: Request, { params }: { params: Promise<{ id: string }> }) {
  const { id } = await params
  const payload = await request.text()
  return proxyRequest("PUT", id, payload)
}
