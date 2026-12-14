drop policy media_write on storage.objects;
create function public.upload_permit() returns uuid language plpgsql security definer set search_path=public,pg_temp as $$
declare u uuid:=private.me();
begin
 if u is null or not private.allow('upload/'||u::text,10) then raise exception 'denied';end if;
 return u;
end $$;
revoke all on function upload_permit() from public,anon;
grant execute on function upload_permit() to authenticated;
