-- Game Mancing: save online + peringkat pemain.
-- Jalankan SEKALI di Supabase project GAME: SQL Editor > New query > tempel > Run.
-- Aman dijalankan ulang.

create table if not exists public.fishing_saves (
  uid        text primary key,
  name       text   not null default 'Pemain',
  level      int    not null default 1,
  xp         bigint not null default 0,
  koin       bigint not null default 0,
  caught     int    not null default 0,
  data       jsonb  not null default '{}'::jsonb,
  rev        int    not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint fishing_saves_uid_fmt check (uid ~ '^[A-Za-z0-9_-]{6,64}$')
);

create index if not exists fishing_saves_rank_idx
  on public.fishing_saves (level desc, xp desc);

-- Tabel dikunci: tidak ada akses langsung dari anon key.
-- Semua akses lewat fungsi di bawah (security definer).
alter table public.fishing_saves enable row level security;
revoke all on table public.fishing_saves from anon, authenticated;

-- Muat save milik satu akun
create or replace function public.ak_load(p_uid text)
returns jsonb
language sql
security definer
set search_path = public
as $$
  select jsonb_build_object('rev', rev, 'data', data)
  from public.fishing_saves
  where uid = p_uid;
$$;

-- Simpan save. Menolak (conflict) bila server punya versi lebih baru
-- dari versi dasar yang dikirim klien, supaya tidak menimpa progres perangkat lain.
create or replace function public.ak_save(
  p_uid text, p_name text, p_level int, p_xp bigint,
  p_koin bigint, p_caught int, p_data jsonb, p_base_rev int
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  cur_rev  int;
  cur_data jsonb;
  new_rev  int;
  nm       text;
begin
  if p_uid is null or p_uid !~ '^[A-Za-z0-9_-]{6,64}$' then
    return jsonb_build_object('ok', false, 'error', 'uid');
  end if;
  if p_data is null or jsonb_typeof(p_data) <> 'object'
     or octet_length(p_data::text) > 300000 then
    return jsonb_build_object('ok', false, 'error', 'data');
  end if;

  nm := left(btrim(coalesce(p_name, '')), 24);
  if nm = '' then nm := 'Pemain'; end if;

  select rev, data into cur_rev, cur_data
  from public.fishing_saves where uid = p_uid for update;

  if found then
    if cur_rev > coalesce(p_base_rev, 0) then
      return jsonb_build_object('ok', false, 'conflict', true,
                                'rev', cur_rev, 'data', cur_data);
    end if;
    new_rev := cur_rev + 1;
    update public.fishing_saves set
      name = nm,
      level = least(greatest(coalesce(p_level, 1), 1), 999),
      xp = greatest(coalesce(p_xp, 0), 0),
      koin = greatest(coalesce(p_koin, 0), 0),
      caught = greatest(coalesce(p_caught, 0), 0),
      data = p_data,
      rev = new_rev,
      updated_at = now()
    where uid = p_uid;
  else
    new_rev := 1;
    insert into public.fishing_saves (uid, name, level, xp, koin, caught, data, rev)
    values (p_uid, nm,
            least(greatest(coalesce(p_level, 1), 1), 999),
            greatest(coalesce(p_xp, 0), 0),
            greatest(coalesce(p_koin, 0), 0),
            greatest(coalesce(p_caught, 0), 0),
            p_data, new_rev);
  end if;

  return jsonb_build_object('ok', true, 'rev', new_rev);
end;
$$;

-- Peringkat pemain (uid tidak ikut dikirim ke klien)
create or replace function public.ak_leaderboard(p_uid text default null, p_limit int default 50)
returns jsonb
language sql
security definer
set search_path = public
as $$
  with r as (
    select uid, name, level, xp, caught,
           row_number() over (order by level desc, xp desc, updated_at asc) as pos
    from public.fishing_saves
  )
  select jsonb_build_object(
    'top', coalesce((
      select jsonb_agg(jsonb_build_object(
               'pos', pos, 'name', name, 'level', level,
               'xp', xp, 'caught', caught, 'me', (uid = p_uid)) order by pos)
      from r
      where pos <= least(greatest(coalesce(p_limit, 50), 1), 100)
    ), '[]'::jsonb),
    'me', (
      select jsonb_build_object('pos', pos, 'name', name, 'level', level,
                                'xp', xp, 'caught', caught)
      from r where uid = p_uid
    ),
    'total', (select count(*) from r)
  );
$$;

revoke execute on function public.ak_load(text) from public;
revoke execute on function public.ak_save(text, text, int, bigint, bigint, int, jsonb, int) from public;
revoke execute on function public.ak_leaderboard(text, int) from public;
grant execute on function public.ak_load(text) to anon, authenticated;
grant execute on function public.ak_save(text, text, int, bigint, bigint, int, jsonb, int) to anon, authenticated;
grant execute on function public.ak_leaderboard(text, int) to anon, authenticated;
