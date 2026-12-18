# POLARIX Social backend

POLARIX Social is designed to use the Minecraft Java account already logged into the running game instance. Players will not create a second POLARIX account.

## Current client status

The mod reads the active Minecraft profile name from the game session. The Social screen is still a UI placeholder; it does not yet connect to a live service.

## Architecture

- Minecraft client reads the signed-in profile and performs the official Minecraft session join proof locally.
- POLARIX Edge Functions create a short-lived one-time challenge, verify the proof against Minecraft's session service, and issue a short-lived POLARIX session.
- Supabase Postgres stores profiles, friend requests, friendships, messages, presence, and notifications.
- Realtime later delivers message and presence updates to clients.

The Minecraft access token must stay on the player's computer. The mod must never send that token, a Microsoft password, or the Supabase service-role key to POLARIX servers. A username/UUID by itself is not proof of ownership.

## Database setup

1. Create a Supabase project.
2. Open SQL Editor in the Supabase dashboard.
3. Run the contents of docs/SOCIAL_DATABASE.sql.
4. Keep the project's service-role key private. It belongs only in Edge Function secrets, never in gradle.properties, source code, or the published JAR.

The schema intentionally has Row Level Security enabled and no public table policies. All requests must pass through trusted Edge Functions that verify the player's POLARIX session and enforce participant/friendship checks.

## Deployed backend foundation

The `polarix-social` Edge Function is deployed to the Polarix Social Supabase project. It currently supports:
- `challenge`: creates a short-lived, one-time challenge bound to the Minecraft profile claimed by the running client.
- `verify`: checks the proof with Minecraft's official `hasJoined` session endpoint, verifies the returned UUID/name, registers the profile, and issues a random 30-day POLARIX session.
- `me`: validates a POLARIX bearer session and returns its verified profile.
- `logout`: revokes the POLARIX session.

The Edge Function uses the project's server-side Supabase environment credentials. Those credentials are never placed in the mod or repository. The function is configured for custom POLARIX session authentication (`verify_jwt = false`); it performs its own session-token validation on protected actions.

The client URL and publishable key are not passwords, but the backend must still enforce authorization. The service-role key is secret.

## Identity proof flow

1. Client reads the signed-in Minecraft profile from the running instance.
2. Client requests a one-time challenge from POLARIX.
3. Client uses its local Minecraft session credential to submit that challenge to the official Minecraft session join endpoint. The credential never leaves the client.
4. POLARIX asks the official session service to verify the matching hasJoined result and checks the returned UUID against the expected profile.
5. POLARIX consumes the challenge once and issues a short-lived POLARIX session bound to that verified UUID.
6. Every social API call validates that POLARIX session. Expired or replayed challenges are rejected.

Do not replace this with trusting a client-supplied UUID/name. Do not use a separate POLARIX password or ask users to sign in again.

## Feature rollout

1. Verified instance-account authentication and profile registration.
2. Friend search, requests, accept/decline, and removal.
3. Direct messages and unread notifications.
4. Online/away/offline presence with heartbeat and expiry.
5. Game invites and server join details.

Game invites must never expose private server information to non-friends. Message and request endpoints need rate limits and input validation.
