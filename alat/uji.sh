#!/bin/bash
# Menjalankan semua uji: aturan aplikasi dan halaman HP (Java), lalu tampilan (Chromium).
# Butuh JDK 17+, Python 3 dengan alat/requirements.txt, dan pustaka org.json versi Android
# (Ubuntu: sudo apt install libandroid-json-org-java).
set -euo pipefail
cd "$(dirname "$0")/.."
JSON_JAR=${JSON_JAR:-/usr/share/maven-repo/org/json/json/debian-android/json-debian-android.jar}
PAKET=app/src/main/java/com/layaranak/tv
mkdir -p build/uji/kelas
javac -nowarn -encoding UTF-8 -d build/uji/kelas -cp "$JSON_JAR" $PAKET/{Core,Feed,Kendali,PhoneServer,Status,Kanal,Hadir,Unduh,Sertifikat}.java uji/T.java
java -cp "build/uji/kelas:$JSON_JAR" T x > build/uji/mesin.log 2>&1 &
SERVER=$!
trap 'kill $SERVER 2>/dev/null || true' EXIT
for _ in $(seq 40); do grep -q '^PORT' build/uji/mesin.log && break; kill -0 $SERVER 2>/dev/null || break; sleep 0.5; done
grep -q '^PORT 8090' build/uji/mesin.log || { cat build/uji/mesin.log; echo 'Uji mesin gagal'; exit 1; }
python3 uji/uji_kanal.py
python3 uji/uji_hp.py 2>&1 | tee build/uji/tampilan.log
python3 uji/uji_tampilan.py 2>&1 | tee -a build/uji/tampilan.log
python3 uji/uji_santai.py 2>&1 | tee -a build/uji/tampilan.log
if grep -qE '^GAGAL|Traceback|^error.*\[.+\]' build/uji/tampilan.log; then echo 'Uji tampilan gagal'; exit 1; fi
echo "Semua uji lolos: $(grep -c '^ok' build/uji/mesin.log) mesin, $(grep -c '^ok' build/uji/tampilan.log) tampilan"
