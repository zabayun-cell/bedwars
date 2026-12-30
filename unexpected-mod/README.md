# UNEXPECTED Beta 0.0.3 (belum dikompilasi)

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

## Beta 0.0.3 (belum dikompilasi/diuji di game)
Perintah (cheats): `/unexpected visit` memunculkan pintu, buka untuk masuk. `/unexpected return` memunculkan pintu pulang.
`/unexpected trigger <event>`, `/unexpected quest <id>`, `/unexpected bloodmoon`, `/unexpected nightmare <jenis>`, `/unexpected reload`.
Buat WORLD BARU untuk menguji struktur dan biome: `/locate structure unexpected:abandoned_mall`.

Isi: 31 biome, 26 struktur x 3 variasi, 47 entitas, 50 Survivor Notes, 40 tulisan papan, 4 musik,
gerbang pintu, jebakan pelat (petunjuk: chiseled deepslate; hancurkan pelat untuk mematikan).

Tambahan: permukaan tanah khas 16 biome, pintu Haunted Door sendiri, 7 blok, Old Radio, Encounter Journal
(/unexpected log), jebakan tripwire/lantai runtuh/peti palsu/pintu terkunci/pintu palsu, mobil, terowongan,
ambient per biome, sanity, lorong berulang, kejadian di struktur, event anomali. Struktur kini hanya di Horror Dimension.

Belum/terbatas: Encounter Log berupa teks chat (bukan layar UI); intensitas kabut belum bisa diatur;
animasi monster masih sederhana; bentuk gunung/lembah semua biome sama (hanya permukaan yang beda);
fake safe room belum ada. Seluruhnya BELUM dikompilasi atau diuji di game.
