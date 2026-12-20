export const BASE = "http://localhost:8080/api";

export async function api<T>(
  path: string, token = "", method = "GET", body?: unknown
): Promise<T> {
  const response = await fetch(BASE + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: "Bearer " + token } : {})
    },
    ...(body !== undefined ? { body: JSON.stringify(body) } : {})
  });
  if (!response.ok) {
    if (response.status === 401)
      throw new Error("Login failed or session expired. Please sign in again.");
    let message = "Request failed (" + response.status + ")";
    try {
      const data = await response.json();
      if (data.message) message = data.message;
    } catch { /* response may not contain JSON */ }
    throw new Error(message);
  }
  return response.json() as Promise<T>;
}
