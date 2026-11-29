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

# Robot : 1500 touchers et gestes au hasard dans toute l'appli (graine fixe : reproductible).
# Au moindre plantage, la publication est refusée et l'erreur affichée. Un blocage (ANR) n'est qu'un
# avertissement : l'émulateur de la CI dessine la carte sans carte graphique et peut être lent.
adb logcat -c
adb shell monkey -p com.masar -s 42 --throttle 60 --pct-syskeys 0 --pct-appswitch 0 \
  --ignore-security-exceptions --ignore-timeouts -v 1500 > monkey.txt 2>&1 || true
adb logcat -d -b crash > crash-monkey.txt || true
if grep -q "// NOT RESPONDING" monkey.txt; then
  echo "::warning::Blocage pendant l'essai au hasard (lenteur de l'émulateur ?)"
  grep -A20 "// NOT RESPONDING" monkey.txt | head -30
fi
if grep -q "// CRASH" monkey.txt || [ -s crash-monkey.txt ]; then
  echo "::error::La version release plante pendant l'essai au hasard (monkey)"
  grep -A40 "// CRASH" monkey.txt | head -80
  cat crash-monkey.txt
  adb uninstall com.masar >/dev/null 2>&1 || true
  exit 1
fi
echo "Essai au hasard réussi : $(grep -c ':Sending' monkey.txt || true) actions sans plantage."
# Désinstallée ensuite : les tests installent la version debug, de numéro plus petit.
adb uninstall com.masar >/dev/null 2>&1 || true
