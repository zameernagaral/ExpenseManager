#!/usr/bin/env bash
set -euo pipefail

package_type="${1:?Pass dmg or exe}"
platform="${2:?Pass the platform name}"
case "$package_type:$(uname -s)" in
  dmg:Darwin)
    platform_options=(--mac-package-identifier com.ledgerlite.desktop)
    ;;
  exe:MINGW*|exe:MSYS*)
    platform_options=(--win-per-user-install --win-menu --win-shortcut
      --win-upgrade-uuid f5d38c96-6c48-47b7-a986-5cc1f9761805)
    ;;
  *)
    echo "Build the DMG on macOS and the EXE on Windows with WiX 3." >&2
    exit 1
    ;;
esac

mvn -B -ntp -DskipTests clean package dependency:copy-dependencies \
  -DincludeScope=runtime -DoutputDirectory=target/desktop-input

jar_files=(target/ledgerlite-*.jar)
[[ ${#jar_files[@]} -eq 1 && -f "${jar_files[0]}" ]]
main_jar="${jar_files[0]##*/}"
cp "${jar_files[0]}" target/desktop-input/
app_version="${main_jar#ledgerlite-}"
app_version="${app_version%.jar}"
app_version="${app_version%-SNAPSHOT}"

jpackage --type "$package_type" --name LedgerLite --app-version "$app_version" \
  --dest target/installers --input target/desktop-input \
  --main-jar "$main_jar" --main-class com.ledgerlite.DesktopLauncher \
  --add-modules java.se,jdk.unsupported,jdk.crypto.ec \
  --java-options '--enable-native-access=ALL-UNNAMED' "${platform_options[@]}"

installers=(target/installers/*."$package_type")
[[ ${#installers[@]} -eq 1 && -f "${installers[0]}" ]]
mv "${installers[0]}" "target/installers/LedgerLite-$app_version-$platform.$package_type"
