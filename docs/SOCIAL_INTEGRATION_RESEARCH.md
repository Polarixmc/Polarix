# POLARIX social integration research

## Candidate: FriendMod
- Targets Fabric on Minecraft 1.21.11 and Java 21.
- Advertises friend requests, persistent chat, presence, notifications, and world/server invites.
- Uses its own service; no public stable integration API has been verified.
- Do not add as a hard dependency until its API, redistribution terms, and compatibility are confirmed.

## Candidate: Essential
- Supports Fabric 1.21.11 and provides friends, chat, presence, and world hosting.
- Its license is ARR. Do not bundle, redistribute, or copy its implementation.
- No public integration API has been verified.

## Candidate: FriendLink
- Experimental Fabric project for Minecraft 1.21.11 through newer versions.
- Uses Microsoft friend presence and peer-to-peer transport.
- Focuses on joining friends' worlds, not a full persistent cross-server chat service.
- GPL-3.0-or-later; review licensing and API before considering a compile/runtime dependency.

## Recommendation
Build POLARIX's own social UI behind an adapter interface. First investigate whether FriendMod or Essential exposes a supported API. If neither does, use an independently hosted POLARIX backend for friend requests, presence, and direct messages. Keep all social networking optional and never block the core client from launching when the service is offline.
