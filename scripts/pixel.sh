#!/bin/bash
# Every operation targets one explicitly selected device. No silent defaults.
set -euo pipefail
serial=${1:?Usage: scripts/pixel.sh SERIAL inspect|install|home}
action=${2:-inspect}
pkg=net.maxritter.paperquiet
cd "$(dirname "$0")/.."
phone() { adb -s "$serial" "$@"; }
[[ $(phone get-state) == device ]] || exit 1
model=$(phone shell getprop ro.product.model)
level=$(phone shell getprop ro.build.version.sdk)
printf 'Target %s · Android API %s\n' "$model" "$level"
if [[ $level -lt 35 ]]; then echo "Android 15 or newer required."; exit 1; fi
case "$action" in
    inspect)
        phone shell cmd role get-role-holders android.app.role.HOME
        phone shell pm list packages "$pkg"
        ;;
    install)
        ./gradlew :app:assemblePersonal
        phone install --no-incremental -r app/build/outputs/apk/personal/app-personal.apk
        phone shell am start -W -n "$pkg/.MainActivity"
        ;;
    home) phone shell am start -a android.settings.HOME_SETTINGS ;;
    *) echo "Use inspect, install or home."; exit 2 ;;
esac
