# POLARIX Staff Ranks

Default ranks: Owner, Co-Owner, Admin, Moderator, and Contributor.

The Owner account is reserved for Minecraft username `ArkoVrGtag`. The backend binds the reserved name to a UUID only after Mojang session proof succeeds, and only once. The owner UUID is stored in `polarix_rank_bootstrap`.

The Edge Function exposes `ranks`, `create_rank`, `assign_rank`, and `remove_rank`. It checks server-side rank permissions, prevents non-owners from assigning Owner, and prevents staff from assigning ranks at or above their own priority.

All rank tables have RLS enabled and no public policies. Only the Edge Function service role accesses them. Never expose the service-role key in the client.
