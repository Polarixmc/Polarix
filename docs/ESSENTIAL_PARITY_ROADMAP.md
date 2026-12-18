# POLARIX feature roadmap

This roadmap tracks an original POLARIX implementation inspired by the convenience and breadth of all-in-one Minecraft clients. It does not copy Essential's proprietary code, branding, or assets.

## Current foundation
- Fabric client mod for Minecraft Java 1.21.11.
- Icy-blue pixel-styled menu and vanilla button/inventory/hotbar overlays.
- Existing HUD toggles: keystrokes, FPS, coordinates, armor durability, potion timers, combat info, and custom crosshair.
- Existing POLARIX Social backend: Minecraft-session verification, profiles, friend requests, friendships, direct messages, notifications, and presence.
- Existing menu sections: Combat, Visuals, HUD, Modes, Social, Settings.

## Delivery phases

### Phase 1 — Social groups and play-together
- Party creation, membership, leader controls, invitations, and leave/disband flows.
- Online friend presence and game invitations.
- Party chat and invite notifications.
- Clear offline/error states and server-safe invite handling.

### Phase 2 — Profiles and personalization
- Public player profiles and privacy controls.
- Saved client profiles and per-server settings.
- Minecraft skin preview, skin presets, and outfit organization.
- Cosmetic/emote framework using original or properly licensed assets.

### Phase 3 — Screenshots and sharing
- In-game screenshot gallery.
- Screenshot preview, crop/annotation tools, and local export.
- Optional opt-in sharing with explicit privacy controls.

### Phase 4 — World hosting
- Research and implement a secure, scalable hosting service.
- Private/public worlds, invite codes, access controls, and host moderation.
- Connection lifecycle, capacity limits, abuse prevention, and operational monitoring.
- Hosting is a separate infrastructure project; a client mod alone cannot provide reliable public hosting.

### Phase 5 — Client feature parity and polish
- Draggable HUD editor, keybind editor, and persistent settings.
- More PvP quality-of-life modules, visual effects, and accessibility options.
- Consistent icy-blue pixel styling across every POLARIX screen.
- Compatibility testing, performance profiling, and documentation.

## Safety and implementation rules
- Keep POLARIX client-side features fair-play oriented; do not add kill aura, reach extensions, automated attacks, or other cheating modules.
- Never ship Supabase service-role credentials or Microsoft access tokens to POLARIX servers.
- Keep private social data behind authenticated Edge Function actions and server-side authorization.
- Treat every feature as incomplete until it is implemented, built, and tested. Roadmap entries are plans, not claims of existing functionality.
