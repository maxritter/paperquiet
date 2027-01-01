#!/usr/bin/env bash
# No private keys in the repository or release artifact. Only the protected job gets a real key.
set -euo pipefail
umask 077
unsigned=${1:?Unsigned website APK required}
output=${2:?Output file required}
mode=${3:?Choose test or release}
work=$(mktemp -d)
trap 'rm -f -- "$work/identity.p12" "$work/password"; rmdir "$work"' EXIT
[[ -f "$unsigned" && "$unsigned" != "$output" ]]
mkdir -p "$(dirname "$output")"
case "$mode" in
  release)
    [[ "${GITHUB_ACTIONS:-}" == true && "${GITHUB_REF:-}" == refs/heads/main &&
       "${GITHUB_EVENT_NAME:-}" == workflow_dispatch ]] || { echo "Use the protected release job."; exit 2; }
    printf '%s' "${APK_KEYSTORE_B64:?Missing release keystore}" | base64 --decode > "$work/identity.p12"
    printf '%s' "${APK_KEYSTORE_PASSWORD:?Missing release password}" > "$work/password"
    unset APK_KEYSTORE_PASSWORD APK_KEYSTORE_B64
    ;;
  test)
    openssl rand -hex 32 > "$work/password"
    keytool -genkeypair -storetype PKCS12 -keystore "$work/identity.p12" -storepass:file "$work/password" \
      -dname "CN=Paperquiet disposable emulator check" -validity 2 -keyalg RSA -keysize 3072 -alias paperquiet
    ;;
  *) exit 2 ;;
esac
apksigner sign --ks "$work/identity.p12" --ks-key-alias paperquiet --ks-pass "file:$work/password" \
  --v4-signing-enabled false --out "$output" "$unsigned"
apksigner verify "$output"
