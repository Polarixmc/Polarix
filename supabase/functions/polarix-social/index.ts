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


      // One-time Owner bootstrap: only the verified Mojang account with the reserved name can claim it.
      const bootstrapRows = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_username,owner_uuid");
      const bootstrap = bootstrapRows?.[0];
      if (bootstrap && String(bootstrap.owner_username).toLowerCase() === String(verified.name).toLowerCase()) {
        if (!bootstrap.owner_uuid) {
          await db("polarix_rank_bootstrap?singleton=eq.true&owner_uuid=is.null", "PATCH",
            { owner_uuid: challenge.expected_uuid, claimed_at: new Date().toISOString() }, "return=minimal");
        }
      }
      const ownerRows = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_uuid");
      if (ownerRows?.[0]?.owner_uuid === challenge.expected_uuid) {
        const ownerRank = await db("polarix_ranks?name=eq.Owner&select=id&limit=1");
        if (ownerRank?.[0]?.id) {
          await db("polarix_rank_assignments?player_uuid=eq." + challenge.expected_uuid, "DELETE");
          await db("polarix_rank_assignments", "POST", {
            player_uuid: challenge.expected_uuid, rank_id: ownerRank[0].id, assigned_by: challenge.expected_uuid
          }, "resolution=merge-duplicates,return=minimal");
        }
      }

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


    const bearer = req.headers.get("Authorization") ?? "";
    const sessionToken = bearer.startsWith("Bearer ") ? bearer.slice(7) : "";
    let actorUuid: string | null = null;
    if (sessionToken && /^[0-9a-f]{64}$/i.test(sessionToken)) {
      const sessionRows = await db(`polarix_sessions?token_hash=eq.${await sha256(sessionToken)}&revoked_at=is.null&expires_at=gt.${encodeURIComponent(new Date().toISOString())}&select=minecraft_uuid`);
      actorUuid = sessionRows?.[0]?.minecraft_uuid ?? null;
    }

    if (action !== "challenge" && action !== "verify" && action !== "me" && action !== "logout" && !actorUuid) {
      return json({ error: "Unauthorized. Verify your Minecraft account first." }, 401);
    }

    const notify = async (receiver: string, kind: string, payload: unknown = {}) =>
      db("polarix_notifications", "POST", {
        receiver_uuid: receiver, kind, actor_uuid: actorUuid, payload,
      }, "return=minimal");

    if (action === "search_player") {
      const name = String(input.name ?? "").trim();
      if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) return json({ error: "Enter a valid Minecraft username." }, 400);
      const rows = await db(`polarix_profiles?minecraft_name=ilike.${encodeURIComponent(name)}&select=minecraft_uuid,minecraft_name,last_seen_at&limit=5`);
      return json({ players: (rows ?? []).filter((p: any) => p.minecraft_uuid !== actorUuid) });
    }

    if (action === "friends") {
      const links = await db(`polarix_friendships?or=(player_low.eq.${actorUuid},player_high.eq.${actorUuid})&select=player_low,player_high,created_at&order=created_at.desc`);
      const ids = (links ?? []).map((r: any) => r.player_low === actorUuid ? r.player_high : r.player_low);
      if (!ids.length) return json({ friends: [] });
      const inList = ids.map((id: string) => id).join(",");
      const [profiles, presences] = await Promise.all([
        db(`polarix_profiles?minecraft_uuid=in.(${inList})&select=minecraft_uuid,minecraft_name,last_seen_at`),
        db(`polarix_presence?minecraft_uuid=in.(${inList})&select=minecraft_uuid,status,server_name,updated_at`),
      ]);
      const presenceMap = new Map((presences ?? []).map((p: any) => [p.minecraft_uuid, p]));
      return json({ friends: (profiles ?? []).map((p: any) => ({ ...p, presence: presenceMap.get(p.minecraft_uuid) ?? null })) });
    }

    if (action === "requests") {
      const [incoming, outgoing] = await Promise.all([
        db(`polarix_friend_requests?receiver_uuid=eq.${actorUuid}&select=id,sender_uuid,created_at&order=created_at.desc`),
        db(`polarix_friend_requests?sender_uuid=eq.${actorUuid}&select=id,receiver_uuid,created_at&order=created_at.desc`),
      ]);
      const ids = [...(incoming ?? []).map((r: any) => r.sender_uuid), ...(outgoing ?? []).map((r: any) => r.receiver_uuid)];
      const uniqueIds = [...new Set(ids)];
      const profiles = uniqueIds.length ? await db(`polarix_profiles?minecraft_uuid=in.(${uniqueIds.join(",")})&select=minecraft_uuid,minecraft_name`) : [];
      const names = new Map((profiles ?? []).map((p: any) => [p.minecraft_uuid, p.minecraft_name]));
      return json({
        incoming: (incoming ?? []).map((r: any) => ({ ...r, name: names.get(r.sender_uuid) ?? "Unknown" })),
        outgoing: (outgoing ?? []).map((r: any) => ({ ...r, name: names.get(r.receiver_uuid) ?? "Unknown" })),
      });
    }

    if (action === "send_request") {
      const name = String(input.name ?? "").trim();
      if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) return json({ error: "Enter a valid Minecraft username." }, 400);
      const targets = await db(`polarix_profiles?minecraft_name=ilike.${encodeURIComponent(name)}&select=minecraft_uuid,minecraft_name&limit=1`);
      const target = targets?.[0];
      if (!target) return json({ error: "That player hasn't connected to POLARIX Social yet." }, 404);
      if (target.minecraft_uuid === actorUuid) return json({ error: "You can't add yourself." }, 400);
      const low = [actorUuid, target.minecraft_uuid].sort()[0];
      const high = [actorUuid, target.minecraft_uuid].sort()[1];
      const existing = await db(`polarix_friendships?player_low=eq.${low}&player_high=eq.${high}&select=player_low`);
      if (existing?.length) return json({ error: "You're already friends." }, 409);
      const reverse = await db(`polarix_friend_requests?sender_uuid=eq.${target.minecraft_uuid}&receiver_uuid=eq.${actorUuid}&select=id`);
      if (reverse?.length) return json({ error: "This player already sent you a request. Accept it in Requests." }, 409);
      await db("polarix_friend_requests", "POST", { sender_uuid: actorUuid, receiver_uuid: target.minecraft_uuid }, "return=minimal");
      await notify(target.minecraft_uuid, "friend_request", { name: (await db(`polarix_profiles?minecraft_uuid=eq.${actorUuid}&select=minecraft_name`))?.[0]?.minecraft_name });
      return json({ ok: true, message: "Friend request sent." });
    }

    if (action === "respond_request") {
      const id = String(input.requestId ?? "");
      const accept = input.accept === true;
      if (!uuidPattern.test(id)) return json({ error: "Invalid request." }, 400);
      const requests = await db(`polarix_friend_requests?id=eq.${id}&receiver_uuid=eq.${actorUuid}&select=id,sender_uuid`);
      if (!requests?.length) return json({ error: "Request not found." }, 404);
      const other = requests[0].sender_uuid;
      if (accept) {
        const low = [actorUuid, other].sort()[0];
        const high = [actorUuid, other].sort()[1];
        await db("polarix_friendships", "POST", { player_low: low, player_high: high }, "resolution=ignore-duplicates,return=minimal");
        await notify(other, "friend_accepted");
      }
      await db(`polarix_friend_requests?id=eq.${id}`, "DELETE");
      return json({ ok: true });
    }

    if (action === "remove_friend") {
      const other = String(input.uuid ?? "").toLowerCase();
      if (!uuidPattern.test(other)) return json({ error: "Invalid player." }, 400);
      const low = [actorUuid, other].sort()[0];
      const high = [actorUuid, other].sort()[1];
      await db(`polarix_friendships?player_low=eq.${low}&player_high=eq.${high}`, "DELETE");
      return json({ ok: true });
    }

    if (action === "send_message") {
      const receiver = String(input.receiverUuid ?? "").toLowerCase();
      const body = String(input.body ?? "").trim();
      if (!uuidPattern.test(receiver) || body.length < 1 || body.length > 1000) return json({ error: "Message must be 1–1000 characters." }, 400);
      const low = [actorUuid, receiver].sort()[0];
      const high = [actorUuid, receiver].sort()[1];
      const friendship = await db(`polarix_friendships?player_low=eq.${low}&player_high=eq.${high}&select=player_low`);
      if (!friendship?.length) return json({ error: "You can only message POLARIX friends." }, 403);
      const messages = await db("polarix_messages", "POST", { sender_uuid: actorUuid, receiver_uuid: receiver, body }, "return=representation");
      await notify(receiver, "message", { preview: body.slice(0, 80) });
      return json({ message: messages?.[0] ?? { sent: true } });
    }

    if (action === "messages") {
      const other = String(input.withUuid ?? "").toLowerCase();
      if (!uuidPattern.test(other)) return json({ error: "Choose a friend first." }, 400);
      const low = [actorUuid, other].sort()[0];
      const high = [actorUuid, other].sort()[1];
      const friendship = await db(`polarix_friendships?player_low=eq.${low}&player_high=eq.${high}&select=player_low`);
      if (!friendship?.length) return json({ error: "You can only message POLARIX friends." }, 403);
      const rows = await db(`polarix_messages?or=(and(sender_uuid.eq.${actorUuid},receiver_uuid.eq.${other}),and(sender_uuid.eq.${other},receiver_uuid.eq.${actorUuid}))&select=id,sender_uuid,receiver_uuid,body,created_at,read_at&order=created_at.asc&limit=100`);
      await db(`polarix_messages?sender_uuid=eq.${other}&receiver_uuid=eq.${actorUuid}&read_at=is.null`, "PATCH", { read_at: new Date().toISOString() }, "return=minimal");
      return json({ messages: rows ?? [] });
    }

    if (action === "notifications") {
      const rows = await db(`polarix_notifications?receiver_uuid=eq.${actorUuid}&select=id,kind,actor_uuid,payload,created_at,read_at&order=created_at.desc&limit=50`);
      return json({ notifications: rows ?? [] });
    }

    if (action === "mark_notification_read") {
      const id = String(input.id ?? "");
      if (!uuidPattern.test(id)) return json({ error: "Invalid notification." }, 400);
      await db(`polarix_notifications?id=eq.${id}&receiver_uuid=eq.${actorUuid}&read_at=is.null`, "PATCH", { read_at: new Date().toISOString() }, "return=minimal");
      return json({ ok: true });
    }


    if (action === "create_party") {
      const memberships = await db("polarix_party_members?player_uuid=eq." + actorUuid + "&select=party_id");
      if (memberships?.length) return json({ error: "Leave your current party before creating another." }, 409);
      const profiles = await db("polarix_profiles?minecraft_uuid=eq." + actorUuid + "&select=minecraft_name");
      const leaderName = profiles?.[0]?.minecraft_name ?? "Player";
      const requestedName = String(input.name ?? "").trim();
      const partyName = (requestedName || (leaderName + "'s Party")).slice(0, 32);
      const parties = await db("polarix_parties", "POST", { leader_uuid: actorUuid, name: partyName }, "return=representation");
      const party = parties?.[0];
      if (!party?.id) return json({ error: "Could not create party." }, 500);
      await db("polarix_party_members", "POST", { party_id: party.id, player_uuid: actorUuid }, "return=minimal");
      return json({ ok: true, party });
    }

    if (action === "party") {
      const memberships = await db("polarix_party_members?player_uuid=eq." + actorUuid + "&select=party_id,joined_at");
      if (!memberships?.length) return json({ party: null, members: [] });
      const partyId = memberships[0].party_id;
      const parties = await db("polarix_parties?id=eq." + partyId + "&select=id,name,leader_uuid,created_at");
      if (!parties?.length) return json({ party: null, members: [] });
      const memberRows = await db("polarix_party_members?party_id=eq." + partyId + "&select=player_uuid,joined_at&order=joined_at.asc");
      const ids = (memberRows ?? []).map((m: any) => m.player_uuid);
      const profiles = ids.length ? await db("polarix_profiles?minecraft_uuid=in.(" + ids.join(",") + ")&select=minecraft_uuid,minecraft_name") : [];
      const names = new Map((profiles ?? []).map((p: any) => [p.minecraft_uuid, p.minecraft_name]));
      return json({ party: parties[0], members: (memberRows ?? []).map((m: any) => ({
        uuid: m.player_uuid, name: names.get(m.player_uuid) ?? "Unknown",
        leader: m.player_uuid === parties[0].leader_uuid, joinedAt: m.joined_at,
      })) });
    }

    if (action === "invite_party") {
      const name = String(input.name ?? "").trim();
      if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) return json({ error: "Enter a valid Minecraft username." }, 400);
      const memberships = await db("polarix_party_members?player_uuid=eq." + actorUuid + "&select=party_id");
      if (!memberships?.length) return json({ error: "Create or join a party first." }, 409);
      const partyId = memberships[0].party_id;
      const parties = await db("polarix_parties?id=eq." + partyId + "&select=id,name,leader_uuid");
      const party = parties?.[0];
      if (!party || party.leader_uuid !== actorUuid) return json({ error: "Only the party leader can invite players." }, 403);
      const targets = await db("polarix_profiles?minecraft_name=ilike." + encodeURIComponent(name) + "&select=minecraft_uuid,minecraft_name&limit=1");
      const target = targets?.[0];
      if (!target) return json({ error: "That player hasn't connected to POLARIX Social yet." }, 404);
      if (target.minecraft_uuid === actorUuid) return json({ error: "You are already in your party." }, 400);
      const low = [actorUuid, target.minecraft_uuid].sort()[0];
      const high = [actorUuid, target.minecraft_uuid].sort()[1];
      const [memberRows, friendRows] = await Promise.all([
        db("polarix_party_members?party_id=eq." + partyId + "&select=player_uuid"),
        db("polarix_friendships?player_low=eq." + low + "&player_high=eq." + high + "&select=player_low"),
      ]);
      if ((memberRows ?? []).some((m: any) => m.player_uuid === target.minecraft_uuid)) return json({ error: "That player is already in your party." }, 409);
      if ((memberRows ?? []).length >= 8) return json({ error: "Your party is full (8 players maximum)." }, 409);
      if (!friendRows?.length) return json({ error: "You can only invite POLARIX friends." }, 403);
      const existing = await db("polarix_party_invites?party_id=eq." + partyId + "&receiver_uuid=eq." + target.minecraft_uuid + "&status=eq.pending&select=id");
      if (existing?.length) return json({ error: "That player already has a pending invite." }, 409);
      await db("polarix_party_invites", "POST", { party_id: partyId, sender_uuid: actorUuid, receiver_uuid: target.minecraft_uuid }, "return=minimal");
      const actor = await db("polarix_profiles?minecraft_uuid=eq." + actorUuid + "&select=minecraft_name");
      await notify(target.minecraft_uuid, "party_invite", { partyId, partyName: party.name, senderName: actor?.[0]?.minecraft_name ?? "A friend" });
      return json({ ok: true, message: "Party invite sent to " + target.minecraft_name + "." });
    }

    if (action === "party_invites") {
      const invites = await db("polarix_party_invites?receiver_uuid=eq." + actorUuid + "&status=eq.pending&select=id,party_id,sender_uuid,created_at&order=created_at.desc");
      const partyIds = [...new Set((invites ?? []).map((i: any) => i.party_id))];
      const senderIds = [...new Set((invites ?? []).map((i: any) => i.sender_uuid))];
      const [parties, profiles] = await Promise.all([
        partyIds.length ? db("polarix_parties?id=in.(" + partyIds.join(",") + ")&select=id,name") : [],
        senderIds.length ? db("polarix_profiles?minecraft_uuid=in.(" + senderIds.join(",") + ")&select=minecraft_uuid,minecraft_name") : [],
      ]);
      const partyNames = new Map((parties ?? []).map((p: any) => [p.id, p.name]));
      const senderNames = new Map((profiles ?? []).map((p: any) => [p.minecraft_uuid, p.minecraft_name]));
      return json({ invites: (invites ?? []).map((i: any) => ({
        id: i.id, partyId: i.party_id, partyName: partyNames.get(i.party_id) ?? "Party",
        senderUuid: i.sender_uuid, senderName: senderNames.get(i.sender_uuid) ?? "Unknown", createdAt: i.created_at,
      })) });
    }

    if (action === "respond_party_invite") {
      const inviteId = String(input.inviteId ?? "");
      const accept = input.accept === true;
      if (!uuidPattern.test(inviteId)) return json({ error: "Invalid party invitation." }, 400);
      const invites = await db("polarix_party_invites?id=eq." + inviteId + "&receiver_uuid=eq." + actorUuid + "&status=eq.pending&select=id,party_id,sender_uuid");
      const invite = invites?.[0];
      if (!invite) return json({ error: "Invitation not found or already handled." }, 404);
      if (accept) {
        const current = await db("polarix_party_members?player_uuid=eq." + actorUuid + "&select=party_id");
        if (current?.length) return json({ error: "Leave your current party before accepting another invite." }, 409);
        const members = await db("polarix_party_members?party_id=eq." + invite.party_id + "&select=player_uuid");
        if ((members ?? []).length >= 8) return json({ error: "That party is full." }, 409);
        const party = await db("polarix_parties?id=eq." + invite.party_id + "&select=id,name,leader_uuid");
        if (!party?.length) return json({ error: "That party no longer exists." }, 404);
        await db("polarix_party_members", "POST", { party_id: invite.party_id, player_uuid: actorUuid }, "return=minimal");
        await notify(party[0].leader_uuid, "party_joined", { playerUuid: actorUuid });
      }
      await db("polarix_party_invites?id=eq." + inviteId + "&receiver_uuid=eq." + actorUuid + "&status=eq.pending",
        "PATCH", { status: accept ? "accepted" : "declined" }, "return=minimal");
      return json({ ok: true, accepted: accept });
    }

    if (action === "leave_party") {
      const memberships = await db("polarix_party_members?player_uuid=eq." + actorUuid + "&select=party_id");
      if (!memberships?.length) return json({ error: "You are not in a party." }, 404);
      const partyId = memberships[0].party_id;
      const parties = await db("polarix_parties?id=eq." + partyId + "&select=id,leader_uuid");
      if (parties?.[0]?.leader_uuid === actorUuid) {
        await db("polarix_parties?id=eq." + partyId, "DELETE");
        return json({ ok: true, disbanded: true });
      }
      await db("polarix_party_members?party_id=eq." + partyId + "&player_uuid=eq." + actorUuid, "DELETE");
      return json({ ok: true, disbanded: false });
    }


    if (action === "ranks") {
      const [ranks, assignment] = await Promise.all([
        db("polarix_ranks?select=id,name,prefix,color_hex,permissions,priority,is_system&order=priority.desc"),
        db("polarix_rank_assignments?player_uuid=eq." + actorUuid + "&select=rank_id")
      ]);
      const current = assignment?.[0]?.rank_id
        ? (ranks ?? []).find((r: any) => r.id === assignment[0].rank_id) ?? null : null;
      const bootstrap = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_uuid");
      return json({ ranks: ranks ?? [], currentRank: current,
        isOwner: bootstrap?.[0]?.owner_uuid === actorUuid });
    }

    const getActorRank = async () => {
      const rows = await db("polarix_rank_assignments?player_uuid=eq." + actorUuid + "&select=rank_id");
      if (!rows?.length) return null;
      const ranks = await db("polarix_ranks?id=eq." + rows[0].rank_id + "&select=id,name,priority,permissions");
      return ranks?.[0] ?? null;
    };
    const canManageRanks = async (permission: string) => {
      const bootstrap = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_uuid");
      if (bootstrap?.[0]?.owner_uuid === actorUuid) return true;
      const rank = await getActorRank();
      const permissions = Array.isArray(rank?.permissions) ? rank.permissions : [];
      return permissions.includes("*") || permissions.includes(permission);
    };

    if (action === "create_rank") {
      if (!(await canManageRanks("manage_ranks"))) return json({ error: "Only staff with rank-management permission can create ranks." }, 403);
      const name = String(input.name ?? "").trim();
      const prefix = String(input.prefix ?? "").trim().slice(0, 20);
      const color = String(input.color ?? "#8EDBFF");
      const permissions = Array.isArray(input.permissions) ? input.permissions.filter((p: any) => typeof p === "string").slice(0, 20) : [];
      if (!/^[A-Za-z0-9 _-]{1,32}$/.test(name) || !/^#[0-9A-Fa-f]{6}$/.test(color)) return json({ error: "Enter a valid rank name and hex color." }, 400);
      const result = await db("polarix_ranks", "POST", {
        name, prefix, color_hex: color, permissions, priority: 100
      }, "return=representation");
      return json({ ok: true, rank: result?.[0] ?? null });
    }

    if (action === "assign_rank") {
      if (!(await canManageRanks("assign_ranks"))) return json({ error: "You don't have permission to assign ranks." }, 403);
      const targetName = String(input.username ?? "").trim();
      const rankName = String(input.rankName ?? "").trim();
      if (!/^[A-Za-z0-9_]{1,16}$/.test(targetName)) return json({ error: "Enter a valid Minecraft username." }, 400);
      const targets = await db("polarix_profiles?minecraft_name=ilike." + encodeURIComponent(targetName) + "&select=minecraft_uuid,minecraft_name&limit=1");
      const target = targets?.[0];
      if (!target) return json({ error: "That player hasn't connected to POLARIX Social yet." }, 404);
      const ranks = await db("polarix_ranks?name=eq." + encodeURIComponent(rankName) + "&select=id,name,priority");
      const chosen = ranks?.[0];
      if (!chosen) return json({ error: "Rank not found." }, 404);
      const actorRank = await getActorRank();
      const bootstrap = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_uuid");
      const isOwner = bootstrap?.[0]?.owner_uuid === actorUuid;
      if (chosen.name === "Owner" && !isOwner) return json({ error: "Only the Owner can assign the Owner rank." }, 403);
      if (!isOwner && actorRank && chosen.priority >= actorRank.priority) return json({ error: "You can only assign ranks below your own rank." }, 403);
      await db("polarix_rank_assignments?player_uuid=eq." + target.minecraft_uuid, "DELETE");
      await db("polarix_rank_assignments", "POST", {
        player_uuid: target.minecraft_uuid, rank_id: chosen.id, assigned_by: actorUuid
      }, "resolution=merge-duplicates,return=minimal");
      return json({ ok: true, username: target.minecraft_name, rank: chosen.name });
    }

    if (action === "remove_rank") {
      if (!(await canManageRanks("assign_ranks"))) return json({ error: "You don't have permission to remove ranks." }, 403);
      const targetName = String(input.username ?? "").trim();
      const targets = await db("polarix_profiles?minecraft_name=ilike." + encodeURIComponent(targetName) + "&select=minecraft_uuid&limit=1");
      if (!targets?.length) return json({ error: "Player not found." }, 404);
      const bootstrap = await db("polarix_rank_bootstrap?singleton=eq.true&select=owner_uuid");
      if (targets[0].minecraft_uuid === bootstrap?.[0]?.owner_uuid) return json({ error: "The Owner rank cannot be removed." }, 403);
      await db("polarix_rank_assignments?player_uuid=eq." + targets[0].minecraft_uuid, "DELETE");
      return json({ ok: true });
    }

    if (action === "presence") {
      const status = String(input.status ?? "online");
      const serverName = String(input.serverName ?? "").slice(0, 100);
      if (!["online", "away", "in_game", "offline"].includes(status)) return json({ error: "Invalid presence status." }, 400);
      await db("polarix_presence?on_conflict=minecraft_uuid", "POST", {
        minecraft_uuid: actorUuid, status, server_name: serverName || null, updated_at: new Date().toISOString(),
      }, "resolution=merge-duplicates,return=minimal");
      await db(`polarix_profiles?minecraft_uuid=eq.${actorUuid}`, "PATCH", { last_seen_at: new Date().toISOString() }, "return=minimal");
      return json({ ok: true });
    }

    return json({ error: "Unknown action" }, 400);
  } catch (error) {
    console.error("POLARIX Social request failed:", error instanceof Error ? error.message : "unknown error");
    return json({ error: "POLARIX Social is temporarily unavailable" }, 500);
  }
});