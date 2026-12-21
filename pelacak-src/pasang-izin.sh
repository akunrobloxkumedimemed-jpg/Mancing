#!/bin/sh
# Jalankan sekali (dari mana saja): tambah izin INTERNET, WRITE_SETTINGS, VIBRATE ke AndroidManifest kalau belum ada
cd "$(dirname "$0")" || exit 1
M=app/src/main/AndroidManifest.xml
T="${TMPDIR:-/tmp}"
add() {
  if grep -q "$1" "$M"; then
    echo "sudah ada: $1"
    return
  fi
  N=$(grep -n '<application' "$M" | head -1 | cut -d: -f1)
  if [ -z "$N" ]; then
    echo "GAGAL: <application tidak ketemu di $M"
    return
  fi
  head -n $((N-1)) "$M" > "$T/m.new"
  echo "    <uses-permission android:name=\"$1\" />" >> "$T/m.new"
  tail -n +$N "$M" >> "$T/m.new"
  cp "$T/m.new" "$M"
  echo "ditambah: $1"
}
add android.permission.INTERNET
add android.permission.WRITE_SETTINGS
add android.permission.VIBRATE
echo "Cek hasil: grep -c uses-permission $M"
