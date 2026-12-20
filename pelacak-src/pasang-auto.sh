#!/bin/sh
# Jalankan sekali dari folder pelacak-src: daftarkan layanan Auto Mancing ke AndroidManifest
M=app/src/main/AndroidManifest.xml
if grep -q 'AutoTapService' "$M"; then
  echo "Layanan auto sudah terdaftar, aman."
  exit 0
fi
cat > /tmp/auto_svc.xml <<'XML'
        <service
            android:name=".AutoTapService"
            android:exported="true"
            android:label="Pelacak Pancingan Auto"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/auto_tap_config" />
        </service>
XML
N=$(grep -n '</application>' "$M" | tail -1 | cut -d: -f1)
if [ -z "$N" ]; then echo "Gagal: </application> tidak ketemu di $M"; exit 1; fi
head -n $((N-1)) "$M" > /tmp/m.new
cat /tmp/auto_svc.xml >> /tmp/m.new
tail -n +$N "$M" >> /tmp/m.new
mv /tmp/m.new "$M"
echo "Layanan auto didaftarkan."
