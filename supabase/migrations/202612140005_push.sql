create function public.push_targets(event_id uuid) returns jsonb language sql stable security definer set search_path=public,pg_temp as $$
 select jsonb_build_object('kind',n.kind,'tokens',jsonb_agg(distinct s.push))
 from notifications n join user_sessions s on n.uid=s.uid where n.id=event_id and s.expires>now() and s.push is not null
 and n.created_at>now()-interval '5 minutes' group by n.kind $$;
revoke all on function push_targets(uuid) from public,anon,authenticated;
grant execute on function push_targets(uuid) to service_role;
