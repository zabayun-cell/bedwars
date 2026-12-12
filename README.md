# BedWarsSimple (Paper 26.3)

## Build
Butuh Java 25 dan Maven. Di folder ini jalankan:

    mvn package

Hasilnya `target/BedWarsSimple-1.0.jar`. Taruh di folder `plugins/`, lalu restart server.

Tanpa install apa-apa: upload isi folder ini ke repo GitHub (termasuk folder `.github`),
buka tab Actions, tunggu selesai, download jar dari bagian Artifacts.

## Arena otomatis
Sebagai OP, berdiri di tempat yang jauh dari base lalu ketik `/bw buildarena`. Arena 2 tim dibuat di ketinggian y=180. Kalau diketik lagi (dalam 80 block dari arena), arena lama dibongkar dan dibangun ulang; bangunan tambahan di area arena ikut terhapus.

## Setup arena manual (sebagai OP)
Pakai world khusus arena dan backup dulu.

1. Berdiri di lobby: `/bw setlobby`
2. Per tim (red, blue, green, yellow; minimal 2):
   - berdiri di titik spawn: `/bw setspawn red`
   - pasang bed, lihat ke bed-nya: `/bw setbed red`
3. Berdiri di titik generator: `/bw addgen iron`, `/bw addgen gold`, `/bw addgen diamond`
4. Berdiri di tempat shop: `/bw addshop` (klik kanan villager buat belanja)

## Main
`/bw join` (minimal 2 player), lalu admin `/bw start`. `/bw leave` buat keluar, `/bw stop` buat paksa selesai.

## Batasan versi simpel
- Satu arena saja.
- Inventory asli player disimpan di memori: dikembalikan saat keluar/selesai, tapi hilang kalau server crash.
- Jatuh lebih dari 30 block di bawah spawn dianggap mati (ubah `void-depth` di config.yml).
- Mau hapus villager shop: `/kill @e[type=villager,name=SHOP]`
- Mau hapus generator: edit `plugins/BedWarsSimple/config.yml`.
