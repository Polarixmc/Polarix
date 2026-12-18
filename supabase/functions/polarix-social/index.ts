const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });

const encoder = new TextEncoder();
const sha256 = async (value: string) => {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
};

const randomHex = (bytes: number) => {
  const data = crypto.getRandomValues(new Uint8Array(bytes));
  return [...data].map((b) => b.toString(16).padStart(2, "0")).join("");
};

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed" }, 405);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceKey) return json({ error: "Backend configuration is incomplete" }, 503);

  const db = async (path: string, method = "GET", body?: unknown, prefer?: string) => {
    const headers: Record<string, string> = {
      apikey: serviceKey,
      Authorization: `Bearer ${serviceKey}`,
      "Content-Type": "application/json",
    };
    if (prefer) headers.Prefer = prefer;
    const response = await fetch(`${supabaseUrl}/rest/v1/${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    if (!response.ok) throw new Error(`Database request failed (${response.status}): ${text.slice(0, 300)}`);
    return text ? JSON.parse(text) : null;
  };

  try {
    const input = await req.json();
    const action = input?.action;

    if (action === "challenge") {
      const uuid = String(input.uuid ?? "").toLowerCase();
      const name = String(input.name ?? "");
      if (!uuidPattern.test(uuid) || !/^[A-Za-z0-9_]{1,16}$/.test(name)) {
        return json({ error: "A valid signed-in Minecraft profile is required" }, 400);
      }

      const challengeId = crypto.randomUUID();
      const serverId = randomHex(20);
      const expiresAt = new Date(Date.now() + 2 * 60 * 1000).toISOString();
      await db("polarix_auth_challenges", "POST", {
        challenge_id: challengeId,
        expected_uuid: uuid,
        expected_name: name,
        server_id_hash: await sha256(serverId),
        expires_at: expiresAt,
      }, "return=minimal");

      return json({ challengeId, serverId, expiresAt });
    }

    if (action === "verify") {
      const challengeId = String(input.challengeId ?? "");
      const serverId = String(input.serverId ?? "");
      if (!uuidPattern.test(challengeId) || !/^[0-9a-f]{40}$/i.test(serverId)) {
        return json({ error: "Invalid or expired verification challenge" }, 400);
      }

      const challengeRows = await db(
        `polarix_auth_challenges?challenge_id=eq.${encodeURIComponent(challengeId)}&server_id_hash=eq.${await sha256(serverId)}&consumed_at=is.null&expires_at=gt.${encodeURIComponent(new Date().toISOString())}&select=challenge_id,expected_uuid,expected_name`,
      );
      const challenge = challengeRows?.[0];
      if (!challenge) return json({ error: "Invalid or expired verification challenge" }, 401);

      // Consume before contacting Mojang so the same proof cannot be replayed concurrently.
      const consumed = await db(
        `polarix_auth_challenges?challenge_id=eq.${encodeURIComponent(challengeId)}&consumed_at=is.null&expires_at=gt.${encodeURIComponent(new Date().toISOString())}&select=challenge_id`,
        "PATCH",
        { consumed_at: new Date().toISOString() },
        "return=representation",
      );
      if (!consumed?.length) return json({ error: "Verification challenge has already been used" }, 409);

      const verifyUrl = new URL("https://sessionserver.mojang.com/session/minecraft/hasJoined");
      verifyUrl.searchParams.set("username", challenge.expected_name);
      verifyUrl.searchParams.set("serverId", serverId);
      const mojangResponse = await fetch(verifyUrl, { headers: { Accept: "application/json" } });
      if (mojangResponse.status !== 200) return json({ error: "Minecraft session proof was not accepted. Please try again." }, 401);
      const verified = await mojangResponse.json();
      const verifiedUuid = String(verified?.id ?? "").replaceAll("-", "").toLowerCase();
      const expectedUuid = String(challenge.expected_uuid).replaceAll("-", "").toLowerCase();
      if (verifiedUuid !== expectedUuid || String(verified?.name ?? "").toLowerCase() !== String(challenge.expected_name).toLowerCase()) {
        return json({ error: "The verified Minecraft account did not match this game instance" }, 401);
      }

      await db("polarix_profiles?on_conflict=minecraft_uuid", "POST", {
        minecraft_uuid: challenge.expected_uuid,
        minecraft_name: verified.name,
        last_seen_at: new Date().toISOString(),
      }, "resolution=merge-duplicates,return=minimal");

      const token = randomHex(32);
      const expiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();
      await db("polarix_sessions", "POST", {
        token_hash: await sha256(token),
        minecraft_uuid: challenge.expected_uuid,
        expires_at: expiresAt,
      }, "return=minimal");

      return json({
        token,
        expiresAt,
        profile: { uuid: challenge.expected_uuid, name: verified.name },
      });
    }

    if (action === "me" || action === "logout") {
      const bearer = req.headers.get("Authorization") ?? "";
      const token = bearer.startsWith("Bearer ") ? bearer.slice(7) : "";
      if (!/^[0-9a-f]{64}$/i.test(token)) return json({ error: "Unauthorized" }, 401);
      const tokenHash = await sha256(token);
      const now = encodeURIComponent(new Date().toISOString());

      if (action === "logout") {
        await db(`polarix_sessions?token_hash=eq.${tokenHash}&revoked_at=is.null`, "PATCH", { revoked_at: new Date().toISOString() }, "return=minimal");
        return json({ ok: true });
      }

      const sessions = await db(`polarix_sessions?token_hash=eq.${tokenHash}&revoked_at=is.null&expires_at=gt.${now}&select=minecraft_uuid`);
      if (!sessions?.length) return json({ error: "Session expired. Sign in again through Minecraft." }, 401);
      const profiles = await db(`polarix_profiles?minecraft_uuid=eq.${sessions[0].minecraft_uuid}&select=minecraft_uuid,minecraft_name,last_seen_at`);
      if (!profiles?.length) return json({ error: "Profile not found" }, 404);
      return json({ profile: profiles[0] });
    }

    return json({ error: "Unknown action" }, 400);
  } catch (error) {
    console.error("POLARIX Social request failed:", error instanceof Error ? error.message : "unknown error");
    return json({ error: "POLARIX Social is temporarily unavailable" }, 500);
  }
});