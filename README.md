# Fish Kita (Mancing)

Game mancing untuk Animekita, dibuka lewat WebView. Tanpa build: cukup push, Vercel langsung deploy.

## Struktur
```
index.html          halaman utama (kerangka tipis)
css/style.css       semua gaya
js/app.js           kode game (hasil bundle, sudah di-minify)
js/assets-map.js    peta path gambar -> file di /assets
js/assets-shim.js   mengarahkan src gambar ke /assets
js/animekita-bridge.js sambungan Gems ke Animekita (dimuat sebelum app.js)
js/keep-awake.js    layar tetap nyala + matikan menu tahan-lama
js/settings.js      tombol ⚙️: grafis, getar, FPS, notifikasi koneksi, layar error
js/splash.js        layar pembuka animasi laut
js/intro.js         intro sinematik (canvas), diputar sekali per sesi
js/fish-kita-polish.js tema UI, feedback mancing, toko, Gacha, banner event, editor HUD, dan peta pratinjau
css/theme.css       tema laut + panel toko/Gacha, banner event, HUD, toast, dan intro responsif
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
- Visual Gacha memakai ornamen laut CSS orisinal untuk menggantikan gambar/karya lama; harga, peluang, hadiah, dan proses buka peti tetap dari game inti.
- Baju Limited memakai banner dan ilustrasi kostum vektor orisinal; hadiah Gacha diberi ikon sesuai jenisnya, dan kartu Gacha Gaya menampilkan variasi busana, bukan placeholder bintang.
- Tata letak peluang Gacha portrait dirapikan agar statistik Rod dan Natal tetap terbaca tanpa meluber di layar ponsel.
- Tombol layar penuh meminta orientasi landscape; penyembunyian bilah sistem tetap bergantung pada izin WebView Animekita.
- Gacha Rod kini memakai ilustrasi vektor orisinal per joran dengan animasi ringan; animasi mengikuti pengaturan hemat grafis dan reduced motion.
- Hadiah aksesori Gacha Natal kini dapat dipasang dari Lemari dan terlihat pada avatar; dekorasi akuarium juga dapat dipilih dan mengubah tampilan air.
- Umpan hadiah Gacha masuk ke stok umpan yang bisa dipakai saat memancing; stok lama dipindahkan otomatis saat login. Debu Bintang dapat dikonsumsi untuk +10% Luck selama 5 menit; buff tidak menumpuk dan tidak mengubah saldo.

## Sambungan Gems ke Animekita
Buka game dengan `?name=...&uid=<id akun>&gems=<saldo gems akun Animekita>`.
- `gems` di URL jadi saldo awal game (menimpa saldo lama), jadi Gems game = Gems akun Animekita.
- Tiap saldo berubah (gacha, beli, jual ikan) game mengirim ke Animekita:
  `{ "type": "fishkita:gems", "uid": "...", "gems": 460, "delta": -40 }`
  lewat `ReactNativeWebView.postMessage` atau `parent.postMessage`. Animekita tinggal menambah/mengurangi saldo akun sebesar `delta`.
- Game juga mengirim `{ "type": "fishkita:ready", "uid", "gems" }` saat dibuka.
- Kalau saldo di Animekita berubah saat game terbuka (mis. top up), kirim ke game `{ "type": "animekita:gems", "gems": 1234 }`.
- Tanpa parameter `gems`, game memakai saldo sendiri seperti biasa.

## Performa
- `fish-kita-polish.js` tidak lagi memindai seluruh layar saat jari menahan layar (jalan/analog) dan tidak memakai `document.body.innerText` tiap 1,5 detik lagi.

## Top Up Gems (mandiri)
1. Jalankan `supabase-topup.sql` sekali di Supabase game, lalu jalankan baris `insert into public.fishing_admin ...` di bagian bawahnya dengan kata sandi admin buatanmu.
2. Isi `js/topup-config.js`: nomor WA admin, link gambar QRIS, nomor ShopeePay/GoPay/DANA.
3. Pemain: tombol "＋ Top Up" di game -> pilih paket -> metode -> bayar -> "Saya sudah bayar".
4. Admin: buka `/admin-topup.html`, masukkan kata sandi, setujui/tolak transaksi. Gems masuk otomatis ke pemain (maks ~45 detik, atau saat game dibuka lagi).
Top up butuh `uid` (game dibuka dari Animekita dengan akun login). Tidak ada perubahan di Animekita.
