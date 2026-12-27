#!/usr/bin/env bash
# Prepare a clean GitHub-hosted Linux runner. No account, signing or publishing operations.
set -euo pipefail
test "$(uname -sm)" = 'Linux x86_64'
: "${RUNNER_TEMP:?}" "${GITHUB_ENV:?}" "${GITHUB_PATH:?}"
tools="$RUNNER_TEMP/miuix-tools"
downloads="$HOME/.cache/miuix"
mkdir -p "$tools" "$downloads"

fetch() {
    local url=$1 target=$2 digest=$3
    if ! echo "$digest  $target" | sha256sum --check --status; then
        curl --proto '=https' --proto-redir '=https' --location --fail --show-error --silent \
            --retry 4 --retry-all-errors --connect-timeout 30 --max-time 1200 "$url" -o "$target.part"
        echo "$digest  $target.part" | sha256sum --check
        mv "$target.part" "$target"
    fi
}

version=2.4.21-0.1.0
archive="kotlin-native-prebuilt-$version-linux-x86_64.tar.gz"
base=https://maven.eazytec-cloud.com/nexus/repository/maven-public/org/jetbrains/kotlin
fetch "$base/kotlin-native-prebuilt/$version/$archive" "$downloads/$archive" \
    1567a545e421a84aac32104d4c4933f38583f1626350f7b0008ae133451bd716
tar -xzf "$downloads/$archive" -C "$tools"
native="$tools/kotlin-native-prebuilt-linux-x86_64-$version"
test -x "$native/bin/konanc"
echo "CPF_KOTLIN_NATIVE_HOME=$native" >> "$GITHUB_ENV"

# A repository may supply an authorized Huawei download URL for the original ZIP.
sdk="$tools/command-line-tools"
if [[ -n "${HARMONY_TOOLS_URL:-}" ]]; then
    fetch "$HARMONY_TOOLS_URL" "$tools/sdk.zip" a884ba67162d1678a352fbe4eddb233042953429b5bd93802232e0feeb2022c3
    unzip -q "$tools/sdk.zip" -d "$tools"
    rm "$tools/sdk.zip"
else
    # Public split archive for the same tools. Pin both parts before streaming into tar.
    release=https://github.com/ErBWs/ohos-sdk/releases/download/26.0.1.450/ohos-sdk-linux-amd64.tar.gz
    fetch "$release.aa" "$tools/aa" 55a490dcdea26ad51a6cc2522bd4ab1bde6bac0bfcea61bf3f010e0368ae3806
    fetch "$release.ab" "$tools/ab" d815f5a154ffe989dc260bf6fdb4a0c26e701a81402a242834f8f3b0fa0a85f0
    cat "$tools/aa" "$tools/ab" | tar -C "$tools" --no-same-owner -xzf - \
        command-line-tools/{LICENSE.txt,NOTICE.txt,version.txt,bin,hvigor,ohpm,tool,sdk}
    rm "$tools/aa" "$tools/ab"
fi
test -x "$sdk/bin/hvigorw"
test -x "$sdk/bin/ohpm"
cat >> "$GITHUB_ENV" <<EOF
DEVECO_HOME=$sdk
COMMANDLINE_TOOL_DIR=$tools
NODE_HOME=$sdk/tool/node
DEVECO_NODE_HOME=$sdk/tool/node
OHPM_HOME=$sdk/ohpm
HOS_SDK_HOME=$sdk/sdk
DEVECO_SDK_HOME=$sdk/sdk
OHOS_SDK_HOME=$sdk/sdk/default/openharmony
OHOS_NDK_HOME=$sdk/sdk/default/openharmony/native
EOF
printf '%s\n' "$sdk/bin" "$sdk/tool/node/bin" >> "$GITHUB_PATH"
df -h "$tools"
