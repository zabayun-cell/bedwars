# BedWarsSimple (Paper 26.3)

## Build
`mvn package` (Java 25), atau download jar dari tab Actions > Artifacts.

## Admin (OP)
- `/bedwars buildarena` : bikin arena 4 pulau di y=180. Kalau sudah ada arena, dibongkar lalu dibangun ulang (harus dalam 80 block dari arena).
- `/bedwars stop` : hentikan game dan kosongkan antrean.

## Player
Ketik `/bedwars`, pilih:
- SOLO: 2-4 player, semua lawan semua.
- TEAM: merah vs biru, 4-8 player.

Game mulai otomatis (hitung mundur 30 detik, 5 detik kalau penuh). `/bedwars leave` buat keluar.

## Catatan
- Satu arena, satu game dalam satu waktu.
- Inventory asli disimpan di memori: dikembalikan setelah game, hilang kalau server crash.

## Mini games
- `/minigames` : pilih Bed Wars atau Crystal PvP.
- Crystal PvP: admin `/cpvp buildarena` (dari tanah), player `/cpvp` (1v1 atau FFA), `/cpvp leave`.
- Kucing-kucingan: admin `/kejar buildarena` (dari tanah), player `/kejar` atau lewat `/minigames`. 2-5 player, 1 menit.
- NPC: `/npc buat <command> [nama]` (kode warna pakai &), `/npc hapus` (berdiri di dekatnya). Khusus OP.
- Pillar of Fortune: admin `/pof buildarena` (dari tanah, di bawah Y 90), player `/pof` atau lewat `/minigames`. 2-8 player.
- Stand On The Letter: admin `/huruf buildarena` (dari tanah, di bawah Y 90), player `/huruf` atau lewat `/minigames`. 2-8 player.
- Raja Lumpur: admin `/boss buildarena` (dari tanah, di bawah Y 90), player `/boss` atau lewat `/minigames`. 1-5 player.
- `/leaderboard <bw|cpvp|kejar|pof|huruf|boss|total>` (atau `/lb`): 10 pemain dengan menang terbanyak.
- NPC untuk command berspasi pakai `+`, misalnya `/npc buat lb+bw &6JUARA`.
- Ruang leaderboard: admin `/lb set` (berdiri menghadap arah papan) atau `/lb hapus`; player `/lb` untuk teleport, `/lb balik` untuk kembali.
- Event acak (15 menit, jeda 1 jam): `/event` cek jadwal; admin `/event on|off|stop` dan `/event mulai <asam|meteor|zombie|darah|gravitasi|ukuran>`.
- Bansos (tanggal 1, 19.00-20.00 WIB, online dan tidak AFK): admin `/bansos isi`, `/bansos duit <command dengan %player%>`, `/bansos hapusduit`, `/bansos cek`, `/bansos tes`.
- Fiery Footwork: admin `/fiery buildarena` (dari tanah, di bawah Y 90), player `/fiery` atau lewat `/minigames`. 2-5 player.
