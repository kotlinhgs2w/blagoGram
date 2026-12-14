-- ONLY on a disposable local PostgreSQL instance, never on Supabase.
drop schema if exists storage cascade;
drop schema if exists private cascade;
drop schema if exists auth cascade;
drop schema public cascade;
create schema public;
do $$ begin
  if not exists(select from pg_roles where rolname='anon') then
    create role anon; create role authenticated; create role service_role;
  end if;
end $$;
grant usage on schema public to anon,authenticated,service_role;
create schema auth;
create function auth.uid() returns uuid language sql stable as $$
 select (current_setting('request.jwt.claims',true)::jsonb->>'sub')::uuid $$;
create function auth.jwt() returns jsonb language sql stable as $$
 select current_setting('request.jwt.claims',true)::jsonb $$;
create schema storage;
create table storage.buckets(id text primary key,name text,public boolean,file_size_limit bigint,allowed_mime_types text[]);
create table storage.objects(id uuid primary key default gen_random_uuid(),bucket_id text,name text,metadata jsonb);
alter table storage.objects enable row level security;
