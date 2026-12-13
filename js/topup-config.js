/* Pengaturan Top Up Gems. Isi sesuai akun pembayaranmu (sama seperti di Animekita). */
window.FK_TOPUP = {
  adminWa: "",            /* nomor WhatsApp admin, format 628xxxx (untuk kirim bukti bayar) */
  methods: {
    qris:      { name: "QRIS (Semua E-Wallet & Bank)", qrImage: "", holder: "" },   /* qrImage: link gambar QRIS (https://...) atau file di /assets */
    shopeepay: { name: "ShopeePay", number: "", holder: "" },
    gopay:     { name: "GoPay",     number: "", holder: "" },
    dana:      { name: "DANA",      number: "", holder: "" }
  }
};
