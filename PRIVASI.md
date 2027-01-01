# Kebijakan privasi KanalKu

Berlaku sejak versi 1.0, 28 Desember 2026. Bagian bertanda **1.1** berlaku mulai versi 1.1.

KanalKu dibuat untuk anak dan diatur oleh orang tua. Prinsipnya sederhana: KanalKu tidak mengumpulkan data anak.

## Yang disimpan di perangkat

PIN, persetujuan orang tua, daftar kanal, daftar video, video yang diblokir, posisi terakhir menonton, waktu nonton, dan pengaturan. Semuanya hanya ada di perangkat Anda dan hilang saat aplikasi atau datanya dihapus. Daftar video dari YouTube disimpan paling lama 30 hari.

## Yang tidak dikumpulkan

KanalKu tidak meminta nama, foto, lokasi, atau akun. KanalKu tidak punya server sendiri, pelacak, atau iklan.

## Layanan YouTube

KanalKu memakai YouTube API Services untuk menampilkan daftar video, gambar, dan ikon kanal, serta memutar video dengan pemutar YouTube dalam mode privasi. Saat itu YouTube menerima alamat IP dan data teknis pemutaran sesuai kebijakannya sendiri. Kata yang diketik orang tua saat mencari kanal baru juga dikirim ke YouTube, tanpa identitas pengguna. Pencarian di dalam kanal hanya terjadi di perangkat.

- [Ketentuan Layanan YouTube](https://www.youtube.com/t/terms)
- [Kebijakan Privasi Google](https://policies.google.com/privacy)

Dengan memakai KanalKu, Anda juga menyetujui Ketentuan Layanan YouTube. KanalKu tidak meminta Anda masuk ke akun Google atau YouTube.

## Pemeriksaan layanan

Saat dibuka dan setiap 5 menit, aplikasi membaca satu berkas publik di GitHub untuk mengetahui apakah KanalKu masih aktif. Kalau berkas itu tidak terbaca selama 3 hari padahal internet jalan (24 jam di versi 1.0), aplikasi berhenti sementara. Tidak ada data pengguna yang dikirim. GitHub melihat alamat IP seperti pada kunjungan situs biasa.

**1.1:** Berkas itu juga berisi pesan untuk orang tua dan keterangan versi terbaru. Beberapa kali sehari aplikasi membaca daftar kanal untuk pencarian. Versi baru diunduh dari GitHub hanya setelah orang tua memilih **Perbarui**.

## Menghitung perangkat aktif (1.1)

Sekali sehari aplikasi mengambil satu berkas kecil dari GitHub, dan GitHub menghitung berapa kali berkas itu diambil. Dari situ pembuat KanalKu tahu kira-kira berapa perangkat yang memakainya. Tidak ada ID perangkat, nama, daftar kanal, atau tontonan yang dikirim. Hasilnya hanya jumlah, dan bisa dilihat siapa saja di [laporan KanalKu](https://github.com/triresal/kanalku-status/blob/main/LAPORAN.md).

## Kontrol dari HP (1.2)

Orang tua bisa menyambungkan paling banyak 4 HP dengan memindai kode di TV. Sebelum ada HP yang disambungkan, fitur ini mati.

- HP dan TV berhubungan langsung lewat Wi-Fi rumah, tanpa server lain. TV hanya melayani HP selama KanalKu dibuka.
- Judul video yang sedang diputar dan daftar kanal hanya ditampilkan ke HP yang sudah tersambung dan sudah memasukkan PIN.
- PIN tidak pernah dikirim lewat jaringan. HP hanya mengirim buktinya, dan setiap perintah ditandatangani.
- Isi perintah dan judul video tidak disandikan di jaringan rumah. Orang lain di Wi-Fi yang sama tidak bisa mengendalikan TV, tetapi orang yang ahli bisa melihat judulnya.
- HP menampilkan gambar video dan ikon kanal dari YouTube.
- Sambungan bisa diputus kapan saja di TV atau di HP.

Di versi 1.1 ke bawah, halaman pengaturan di HP hanya hidup selama layar **Atur lewat HP** terbuka.

## Perubahan dan kontak

Perubahan kebijakan ditulis di halaman ini. Pertanyaan bisa ditulis di [kanalku-app/issues](https://github.com/triresal/kanalku-app/issues). Halaman itu publik, jadi jangan tulis data pribadi atau data anak.
