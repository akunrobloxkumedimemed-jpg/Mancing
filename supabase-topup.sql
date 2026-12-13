-- Top up Gems untuk Fish Kita (mandiri, tidak menyentuh Animekita).
-- Jalankan SEKALI di Supabase project GAME: SQL Editor > New query > tempel > Run. Aman dijalankan ulang.

-- 1) Paket (1 Gems = Rp1, sama seperti Animekita). Ubah harga/jumlah di sini kalau mau.
create table if not exists public.fishing_topup_packages (
  id     text primary key,
  name   text not null,
  gems   int  not null check (gems > 0),
  price  int  not null check (price > 0),
  tag    text,
  sort   int  not null default 0,
  active boolean not null default true
);
insert into public.fishing_topup_packages (id, name, gems, price, tag, sort) values
  ('starter',  'Starter',   1500,  1500, null,      1),
  ('basic',    'Basic',     2500,  2500, null,      2),
  ('standard', 'Standard',  4000,  4000, 'POPULER', 3),
  ('advanced', 'Advanced', 10000, 10000, null,      4),
  ('premium',  'Premium',  25000, 25000, 'HEMAT',   5),
  ('ultimate', 'Ultimate', 50000, 50000, 'TERBAIK', 6)
on conflict (id) do nothing;

-- 2) Transaksi
create table if not exists public.fishing_topups (
  id          text primary key,
  uid         text not null,
  name        text not null default 'Pemain',
  package_id  text not null,
  gems        int  not null,
  price       int  not null,
  method      text not null,
  status      text not null default 'pending' check (status in ('pending','approved','rejected')),
  claimed     boolean not null default false,
  note        text,
  created_at  timestamptz not null default now(),
  decided_at  timestamptz
);
create index if not exists fishing_topups_uid_idx on public.fishing_topups (uid, created_at desc);
create index if not exists fishing_topups_status_idx on public.fishing_topups (status, created_at);

-- 3) Kunci admin (isi sendiri, lihat bagian bawah)
create table if not exists public.fishing_admin (id int primary key default 1 check (id = 1), secret text not null);

alter table public.fishing_topup_packages enable row level security;
alter table public.fishing_topups          enable row level security;
alter table public.fishing_admin           enable row level security;
revoke all on public.fishing_topup_packages, public.fishing_topups, public.fishing_admin from anon, authenticated;

-- Daftar paket
create or replace function public.ak_topup_packages()
returns jsonb language sql security definer set search_path = public as $$
  select coalesce(jsonb_agg(jsonb_build_object('id',id,'name',name,'gems',gems,'price',price,'tag',tag) order by sort), '[]'::jsonb)
  from public.fishing_topup_packages where active;
$$;

-- Buat transaksi (harga dan jumlah Gems diambil dari server, bukan dari klien)
create or replace function public.ak_topup_create(p_uid text, p_name text, p_package text, p_method text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare pk record; tid text; pend int;
begin
  if p_uid is null or p_uid !~ '^[A-Za-z0-9_-]{6,64}$' then return jsonb_build_object('ok',false,'error','uid'); end if;
  if p_method not in ('qris','shopeepay','gopay','dana') then return jsonb_build_object('ok',false,'error','method'); end if;
  select * into pk from public.fishing_topup_packages where id = p_package and active;
  if not found then return jsonb_build_object('ok',false,'error','package'); end if;
  select count(*) into pend from public.fishing_topups where uid = p_uid and status = 'pending';
  if pend >= 3 then return jsonb_build_object('ok',false,'error','too_many_pending'); end if;
  tid := 'FK-' || to_char(now() at time zone 'Asia/Jakarta','YYMMDD') || '-' || upper(substr(md5(random()::text || clock_timestamp()::text),1,4));
  insert into public.fishing_topups (id, uid, name, package_id, gems, price, method)
  values (tid, p_uid, left(btrim(coalesce(p_name,'')),24), pk.id, pk.gems, pk.price, p_method);
  return jsonb_build_object('ok',true,'id',tid,'gems',pk.gems,'price',pk.price);
end $$;

-- Riwayat milik satu akun
create or replace function public.ak_topup_list(p_uid text)
returns jsonb language sql security definer set search_path = public as $$
  select coalesce(jsonb_agg(to_jsonb(t) order by t.created_at desc), '[]'::jsonb) from (
    select id, package_id, gems, price, method, status, note, created_at
    from public.fishing_topups where uid = p_uid order by created_at desc limit 15
  ) t;
$$;

-- Ambil Gems dari transaksi yang sudah disetujui (sekali saja per transaksi)
create or replace function public.ak_topup_claim(p_uid text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare total int;
begin
  with c as (
    update public.fishing_topups set claimed = true
    where uid = p_uid and status = 'approved' and claimed = false
    returning gems
  ) select coalesce(sum(gems),0) into total from c;
  return jsonb_build_object('gems', total);
end $$;

-- Admin: daftar menunggu + setujui/tolak
create or replace function public.ak_topup_admin_list(p_secret text)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
  if not exists (select 1 from public.fishing_admin where secret = p_secret) then return jsonb_build_object('ok',false); end if;
  return jsonb_build_object('ok',true,'rows', coalesce((
    select jsonb_agg(to_jsonb(t) order by t.created_at desc) from (
      select id, uid, name, package_id, gems, price, method, status, created_at
      from public.fishing_topups order by (status='pending') desc, created_at desc limit 60
    ) t), '[]'::jsonb));
end $$;

create or replace function public.ak_topup_admin_set(p_secret text, p_id text, p_status text, p_note text default null)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
  if not exists (select 1 from public.fishing_admin where secret = p_secret) then return jsonb_build_object('ok',false); end if;
  if p_status not in ('approved','rejected') then return jsonb_build_object('ok',false); end if;
  update public.fishing_topups set status = p_status, note = p_note, decided_at = now()
  where id = p_id and status = 'pending';
  return jsonb_build_object('ok', found);
end $$;

revoke execute on function public.ak_topup_packages() from public;
revoke execute on function public.ak_topup_create(text,text,text,text) from public;
revoke execute on function public.ak_topup_list(text) from public;
revoke execute on function public.ak_topup_claim(text) from public;
revoke execute on function public.ak_topup_admin_list(text) from public;
revoke execute on function public.ak_topup_admin_set(text,text,text,text) from public;
grant execute on function public.ak_topup_packages() to anon, authenticated;
grant execute on function public.ak_topup_create(text,text,text,text) to anon, authenticated;
grant execute on function public.ak_topup_list(text) to anon, authenticated;
grant execute on function public.ak_topup_claim(text) to anon, authenticated;
grant execute on function public.ak_topup_admin_list(text) to anon, authenticated;
grant execute on function public.ak_topup_admin_set(text,text,text,text) to anon, authenticated;

-- 4) WAJIB: isi kunci admin (ganti teks di bawah dengan kata sandi panjang buatanmu, jalankan sekali)
-- insert into public.fishing_admin (id, secret) values (1, 'GANTI-DENGAN-KATA-SANDI-PANJANG')
-- on conflict (id) do update set secret = excluded.secret;
