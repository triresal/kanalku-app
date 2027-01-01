#!/usr/bin/env bash
# Membuat tiga APK untuk uji/uji_update.py: 1.1 dari tag v1.1, lalu 1.2 dan 1.3 dari kode sekarang, dengan kunci tanda tangan yang sama.
# Alamat kabar dan rilisnya diarahkan ke server uji di komputer (10.0.2.2 dari emulator). Kode lain tidak diubah.
# Dikerjakan di salinan, jadi sumber aslinya tetap.
# Ditambah asli-1.0, asli-1.1, dan asli-1.2, yang membaca GitHub sebenarnya, untuk "uji_update.py github".
set -e
cd "$(dirname "$0")/.."
T=build/update; rm -rf $T; mkdir -p $T
J=app/src/main/java/com/layaranak/tv
siapkan() { # mengarahkan kode di folder ini ke server uji
sed -i 's#https://raw.githubusercontent.com/triresal/kanalku-status/main/kabar.json#http://10.0.2.2:8123/kabar.json#; s#https://api.github.com/repos/triresal/kanalku-status/contents/kabar.json#http://10.0.2.2:8123/cadangan.json#; s#Pattern.compile("https://github\\\\.com/#Pattern.compile("(?:http://10\\\\.0\\\\.2\\\\.2:8123|https://github\\\\.com)/#; s#/triresal/kanalku-app/releases/download/v\[\\\\w.\]{1,12}/KanalKu-\[\\\\w.\]{1,12}\\\\.apk#/[\\\\w./-]+#' $J/Status.java
# Perangkat uji tidak boleh ikut terhitung sebagai perangkat aktif.
sed -i 's#https://github.com/triresal/kanalku-status/releases/#http://10.0.2.2:8123/hitung/#' $J/Hadir.java; grep -q '10.0.2.2:8123/hitung' $J/Hadir.java; ! grep -q 'https://github.com/triresal/kanalku-status' $J/Hadir.java
sed -i 's#<application #<application android:usesCleartextTraffic="true" #' app/src/main/AndroidManifest.xml
sed -i 's#web.setWebChromeClient(new WebChromeClient());#web.setWebChromeClient(new WebChromeClient()); WebView.setWebContentsDebuggingEnabled(true);#' $J/MainActivity.java
grep -q '10.0.2.2:8123/kabar.json' $J/Status.java; grep -q '(?:http://10' $J/Status.java; grep -q usesCleartextTraffic app/src/main/AndroidManifest.xml; grep -q setWebContentsDebuggingEnabled $J/MainActivity.java
grep -n 'Pattern APK' $J/Status.java
}
buat() { # kode, nama
  sed -i "s/^VERSI_KODE=.*/VERSI_KODE=$1/; s/^VERSI_NAMA=.*/VERSI_NAMA=$2/" gradle.properties
  bash gradlew -q assembleDebug
  cp app/build/outputs/apk/debug/app-debug.apk "../update/KanalKu-$2.apk"
}

# 1.1 dari kode rilisnya sendiri, supaya yang diuji benar-benar update dari 1.1 dan datanya ikut pindah.
rm -rf build/salinan build/lama; mkdir -p build/salinan build/lama
git archive v1.1 | tar -x -C build/lama
git ls-files -z | xargs -0 cp --parents -t build/salinan
(cd build/lama; siapkan; grep -q '^VERSI_KODE=31$' gradle.properties); (cd build/salinan; siapkan)
[ "$1" = periksa ] && exit 0
(cd build/lama; buat 31 1.1)
(cd build/salinan; buat 32 1.2; buat 33 1.3)

# 1.2, 1.1, dan 1.0 apa adanya, hanya dibuka untuk DevTools dan tidak ikut dihitung sebagai perangkat aktif.
asli() { # nama, asal
  rm -rf build/asli; mkdir -p build/asli; git archive "$2" | tar -x -C build/asli; cd build/asli
  sed -i 's#web.setWebChromeClient(new WebChromeClient());#web.setWebChromeClient(new WebChromeClient()); WebView.setWebContentsDebuggingEnabled(true);#' $J/MainActivity.java
  if [ -f $J/Hadir.java ]; then sed -i 's#https://github.com/triresal/kanalku-status/releases/#http://10.0.2.2:8123/hitung/#' $J/Hadir.java; ! grep -q 'https://github.com/triresal' $J/Hadir.java; fi
  grep -q setWebContentsDebuggingEnabled $J/MainActivity.java
  bash gradlew -q assembleDebug; cp app/build/outputs/apk/debug/app-debug.apk "../update/asli-$1.apk"; cd ../..
}
asli 1.2 HEAD
asli 1.1 v1.1
asli 1.0 v1.0
ls -l build/update
