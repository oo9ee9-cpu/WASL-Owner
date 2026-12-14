-- Applied to Supabase project wvkyalwjjepquhvxfdka.
-- Keep all owner/admin tables private and inaccessible to end-user JWT roles.
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to service_role;
revoke all on all tables in schema private from public, anon, authenticated;
revoke all on all sequences in schema private from public, anon, authenticated;
grant select, insert, update, delete on all tables in schema private to service_role;
grant usage, select on all sequences in schema private to service_role;
alter default privileges in schema private revoke all on tables from public, anon, authenticated;
alter default privileges in schema private revoke all on sequences from public, anon, authenticated;
alter table private.wasl_owner_admins enable row level security;
alter table private.wasl_user_controls enable row level security;
alter table private.wasl_banned_words enable row level security;
alter table private.wasl_moderation_audit enable row level security;
