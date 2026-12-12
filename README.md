# Fish Kita (Mancing)

Game mancing untuk Animekita, dibuka lewat WebView. Tanpa build: cukup push, Vercel langsung deploy.

## Struktur
```
index.html          halaman utama (kerangka tipis)
css/style.css       semua gaya
js/app.js           kode game (hasil bundle, sudah di-minify)
js/assets-map.js    peta path gambar -> file di /assets
js/assets-shim.js   mengarahkan src gambar ke /assets
js/keep-awake.js    layar tetap nyala + matikan menu tahan-lama
js/settings.js      tombol ⚙️: grafis, getar, FPS, notifikasi koneksi, layar error
js/splash.js        layar pembuka gelap
js/intro.js         intro sinematik (canvas), diputar sekali per sesi
css/theme.css       tema gelap + gaya splash dan pengaturan
assets/             gambar (banner, ikan, joran, dll)
supabase.sql        tabel + fungsi ak_load, ak_save, ak_leaderboard
vercel.json         header cache
```

## Pasang di Vercel
Framework **Other**, build command dan output directory kosong. Alamat Vercel diisi di `lib/fishing-config.ts` di Animekita.

## Save online + peringkat
1. Jalankan `supabase.sql` sekali di SQL Editor project Supabase game.
2. Game dibuka dengan `?name=...&uid=<id akun Animekita>`; progres disimpan per akun.
3. Tanpa `uid` game jalan offline.
4. Jangan pernah commit `service_role` / secret key.

## Catatan
- `js/app.js` hasil bundle; kode sumber aslinya tidak ikut repo ini.
- Ganti/ tambah gambar: taruh di `assets/`, daftarkan di `js/assets-map.js`.
