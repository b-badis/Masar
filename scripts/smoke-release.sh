#!/usr/bin/env bash
# Démarre la version release (minifiée par R8, celle qu'on installe sur le téléphone) sur l'émulateur
# et échoue si elle plante à l'ouverture, en affichant la trace de l'erreur.
set -u
APK="$(ls release-apk/*x86_64*.apk | head -1)"
adb uninstall com.masar >/dev/null 2>&1 || true
adb install -r "$APK" || exit 1
adb shell pm grant com.masar android.permission.ACCESS_FINE_LOCATION || true
adb logcat -c
adb shell am start -W -n com.masar/.MainActivity
sleep 20
adb logcat -d -b crash > crash.txt || true
adb logcat -d | grep -E "AndroidRuntime|FATAL|com.masar" | tail -200 > app.txt || true
if [ -s crash.txt ] || ! adb shell pidof com.masar >/dev/null; then
  echo "::error::La version release plante à l'ouverture"
  cat crash.txt app.txt
  adb uninstall com.masar >/dev/null 2>&1 || true
  exit 1
fi
echo "Version release ouverte sans plantage."
# Désinstallée ensuite : les tests installent la version debug, de numéro plus petit.
adb uninstall com.masar >/dev/null 2>&1 || true
