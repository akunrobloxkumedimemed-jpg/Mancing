# Mancing

Game mancing (Anime Fish) untuk Animekita. Satu file `index.html` mandiri, dibuka lewat WebView di aplikasi.

## Pasang di Vercel
1. Push isi folder ini ke repo GitHub `mancing`.
2. Di Vercel: Add New > Project > pilih repo `mancing`. Framework: **Other**. Build command dan output directory dikosongkan.
3. Deploy. Alamatnya diisi di `lib/fishing-config.ts` di Animekita.

## Update game
Ganti `index.html`, lalu `git add`, `git commit`, `git push`. Vercel deploy otomatis dan pemain langsung dapat versi baru, tanpa update APK.

## Save online + peringkat (Supabase)
1. Buka project Supabase khusus game > SQL Editor > tempel isi `supabase.sql` > Run (sekali saja).
2. Game memakai Project URL dan anon/publishable key yang tertanam di `index.html` (key ini memang publik). Jangan pernah commit `service_role` / secret key.
3. Aplikasi membuka game dengan `?name=...&uid=<id akun Animekita>`. Progres disimpan per akun, jadi ikut pindah HP.
4. Tabel `fishing_saves` terkunci (RLS). Klien hanya bisa lewat fungsi `ak_load`, `ak_save`, `ak_leaderboard`.
5. Dibuka tanpa `uid` (misal langsung dari browser) game jalan offline seperti biasa, tanpa sinkron.

## Catatan
- ID akun dikirim dari sisi klien, jadi data ini cocok untuk game santai, belum untuk hadiah bernilai nyata.
- Kalau dua perangkat main bergantian, server menolak penimpaan versi lama dan game memuat ulang progres terbaru.
