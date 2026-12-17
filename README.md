# Scroll Cam

**Scroll Cam** intinya adalah aplikasi Android *hands-free* yang memungkinkan Anda melakukan scroll ke atas/bawah dan *double-tap like* menggunakan gestur tangan melalui kamera depan—tanpa menyentuh layar.

## Gestur yang Didukung
- **☝️ 1 Telunjuk** — Scroll ke konten berikutnya (*Swipe Up*)
- **✌️ 2 Jari (Peace)** — Kembali ke konten sebelumnya (*Swipe Down*)
- **👍 Jempol ke Atas** — *Double-Tap Like* di tengah layar

## Privasi & Keamanan
- Seluruh pemrosesan kamera berjalan **100% lokal di perangkat** menggunakan MediaPipe (`hand_landmarker.task`), tanpa mengunggah gambar/video ke server.
- Layanan Aksesibilitas hanya digunakan untuk memicu gestur swipe/tap (`canPerformGestures="true"`) dengan `canRetrieveWindowContent="false"` dan **tanpa kemampuan membaca isi layar maupun mengambil tangkapan layar**.

## Izin yang Dibutuhkan
1. **Kamera** — Mendeteksi posisi tangan secara real-time.
2. **Notifikasi** — Menampilkan status foreground service aktif & tombol hentikan cepat.
3. **Bebas Optimasi Baterai** — Mencegah sistem mematikan layanan saat dipakai di latar belakang.
4. **Layanan Aksesibilitas** — Mengeksekusi perintah scroll dan double-tap di aplikasi lain.
