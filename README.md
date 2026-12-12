# Mancing

Game mancing (Anime Fish) untuk Animekita. Satu file `index.html` mandiri, dibuka lewat WebView di aplikasi.

## Pasang di Vercel
1. Push isi folder ini ke repo GitHub `mancing`.
2. Di Vercel: Add New > Project > pilih repo `mancing`. Framework: **Other**. Build command dan output directory dikosongkan.
3. Deploy. Salin alamatnya (misal `https://mancing-xxxx.vercel.app`) ke `lib/fishing-config.ts` di Animekita.

## Update game
Ganti `index.html`, lalu `git add`, `git commit`, `git push`. Vercel deploy otomatis dan pemain langsung dapat versi baru, tanpa update APK.

## Catatan
- Versi sekarang masih offline: progres tersimpan di browser/WebView HP masing-masing.
- Jangan pernah commit `service_role key` Supabase. Kunci itu hanya untuk pengaturan Edge Function.
