#!/bin/sh
# Jalankan sekali dari folder pelacak-src: pasang ikon ke AndroidManifest kalau belum ada
M=app/src/main/AndroidManifest.xml
if grep -q 'android:icon' "$M"; then
  echo "Ikon sudah terpasang di manifest, aman."
else
  sed -i 's|<application|<application android:icon="@mipmap/ic_launcher" android:roundIcon="@mipmap/ic_launcher_round"|' "$M"
  echo "Ikon dipasang."
fi
