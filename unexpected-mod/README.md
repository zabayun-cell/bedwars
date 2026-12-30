# UNEXPECTED 0.2.0 (belum dikompilasi)

## Build
1. Pasang JDK 25.
2. Windows: `gradlew.bat build` | Linux/macOS: `./gradlew build`
3. JAR: `build/libs/unexpected-0.1.0.jar` (bukan yang berakhiran -sources).
Atau unggah isi folder ini ke repo GitHub; workflow akan membangunnya (tab Actions > Artifacts).

## Instalasi
Minecraft 1.21.11 + Fabric Loader 0.19.3. Taruh JAR mod dan Fabric API di folder `mods`.

## Dependency
| Nama | Versi | Fungsi | Status | Link |
|---|---|---|---|---|
| Minecraft Java | 1.21.11 | Game | Wajib | https://www.minecraft.net |
| Fabric Loader | 0.19.3 | Memuat mod | Wajib | https://fabricmc.net/use/ |
| Fabric API | 0.141.7+1.21.11 | Dependency mod | Wajib | https://modrinth.com/mod/fabric-api |
| Fabric Loom | 1.20-SNAPSHOT | Plugin build | Hanya build | https://github.com/FabricMC/fabric-loom |
| Gradle | 9.9.4 (wrapper) | Sistem build | Hanya build | https://gradle.org |
| JDK | 25 (bytecode Java 21) | Kompilasi | Hanya build | https://adoptium.net |
Mapping: Mojang official (diunduh Loom). Gson dan SLF4J sudah dibawa Minecraft.

## Perintah (aktifkan cheats)
- `/unexpected visit` : ke dimensi berisi 16 biome
- `/unexpected trigger <event>` (misalnya tall_man, watcher, impossible_door, sign, mimic)
- `/unexpected quest <id>`, `/unexpected abandon`
- `/unexpected bloodmoon`, `/unexpected nightmare <dream|distorted|false_morning|visitor>`
- `/unexpected reload` : baca ulang config/unexpected.json

## Sudah ditulis (BELUM dikompilasi atau diuji di game)
16 biome dengan fog masing-masing, 10 entitas dan perilakunya, random encounters, Impossible Door,
papan, Mimic, reruntuhan, suara ambient, partikel cuaca, 7 quest, Blood Moon, Nightmare,
enam tingkat kelangkaan, konfigurasi, event per pemain untuk multiplayer, aset hasil generate.

## Keterbatasan
- Biome ada di dimensi `unexpected:unknown`, bukan di Overworld.
- Bentuk tanah memakai noise Overworld; pulau melayang dan bangunan disusun dari blok saat pemain mendekat.
- Dynamic Fog dan Blood Moon berupa lapisan warna layar; warna bulan dan langit tidak berubah.
- False Morning hanya lapisan warna terang.
- Model entitas humanoid dengan tambahan khas tiap monster; animasi memakai animasi humanoid bawaan.
- Suara dan tekstur sederhana (dibuat lewat skrip tools_gen.py).
- Tidak ada menu pengaturan di dalam game.
- Intensitas jumpscare hanya mengubah durasinya.

## Update 0.2.0 (belum dikompilasi/diuji)
Perbaikan: entitas /summon langsung hilang; /unexpected visit [biome] mendarat di tanah aman, plus /unexpected return.
Tambahan: 31 entitas + spawn egg + Creative Tab, 6 tingkat rarity (40/25/15/10/7/3), cooldown quest 10 menit,
11 struktur worldgen (uji dengan /locate structure unexpected:hollow_church di world baru).
Belum: kategori block/item di Creative Tab, event baru (Distorted Forest s.d. The Leafless), mobil, terowongan,
radio interaktif, sanity, Encounter Log, ambient per biome, Endless Corridor yang berulang, Something in the Trees,
kejadian di dalam struktur, pengaturan intensitas fog. Animasi khusus dan suara monster masih sederhana.
