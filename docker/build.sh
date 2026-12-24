#!/bin/bash

set -euo pipefail

trim() {
    local value=$1
    value=${value#"${value%%[![:space:]]*}"}
    printf '%s' "${value%"${value##*[![:space:]]}"}"
}

project_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
cd -- "$project_dir"

if [[ ! -r .env ]]; then
    printf 'Create .env from docker/.env.example before building.\n' >&2
    exit 1
fi

declare -A signing
while IFS= read -r line || [[ -n $line ]]; do
    [[ $line == *=* ]] || continue

    name=$(trim "${line%%=*}")
    case "$name" in
        KEYSTORE_FILE|KEYSTORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD)
            signing[$name]=$(trim "${line#*=}")
            ;;
    esac
done < .env

for name in KEYSTORE_FILE KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD; do
    if [[ -z ${signing[$name]:-} ]]; then
        printf 'Missing %s in .env.\n' "$name" >&2
        exit 1
    fi
done

if [[ ! -f ${signing[KEYSTORE_FILE]} || ! -r ${signing[KEYSTORE_FILE]} ]]; then
    printf 'KEYSTORE_FILE must point to a readable keystore.\n' >&2
    exit 1
fi

keystore=$(realpath -- "${signing[KEYSTORE_FILE]}")
build_dir=$(mktemp -d)
trap 'rm -rf -- "$build_dir"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

cp docker/Dockerfile.release "$build_dir/Dockerfile.release"
cp .dockerignore "$build_dir/Dockerfile.release.dockerignore"

local_inputs=("$keystore" "$(realpath -- .env)")
if [[ -f gradle.properties ]]; then
    local_inputs+=("$(realpath -- gradle.properties)")
fi

# Exclude resolved paths even when a local secret is linked under another name.
for path in "${local_inputs[@]}"; do
    [[ $path == "$project_dir/"* ]] || continue

    pattern=${path#"$project_dir/"}
    pattern=${pattern//\\/\\\\}
    pattern=${pattern//\[/\\[}
    pattern=${pattern//\*/\\*}
    pattern=${pattern//\?/\\?}
    pattern=${pattern// /[ ]}
    pattern=${pattern//$'\t'/[$'\t']}
    pattern=${pattern//$'\n'/?}
    printf '\n/%s\n' "$pattern" >> "$build_dir/Dockerfile.release.dockerignore"
done

ln -s -- "$keystore" "$build_dir/release-keystore"
(
    umask 077
    printf '%s\n' \
        'KEYSTORE_FILE=/run/secrets/release_keystore' \
        "KEYSTORE_PASSWORD=${signing[KEYSTORE_PASSWORD]}" \
        "KEY_ALIAS=${signing[KEY_ALIAS]}" \
        "KEY_PASSWORD=${signing[KEY_PASSWORD]}" > "$build_dir/signing.env"
)

secrets=(
    --secret "id=release_keystore,src=$build_dir/release-keystore"
    --secret "id=release_signing_env,src=$build_dir/signing.env"
)
if [[ -f gradle.properties ]]; then
    ln -s -- "$project_dir/gradle.properties" "$build_dir/gradle.properties"
    secrets+=(--secret "id=local_gradle_properties,src=$build_dir/gradle.properties")
fi

printf 'Building Release APK…\n'
# BuildKit does not invalidate cached steps when the signing secrets change.
docker buildx build \
    --file "$build_dir/Dockerfile.release" \
    --no-cache-filter builder \
    "${secrets[@]}" \
    --output "type=local,dest=$build_dir/apk" \
    .

mkdir -p build-output
mv -f -- "$build_dir/apk/app-release.apk" build-output/app-release.apk
printf 'APK saved to %s/build-output/app-release.apk\n' "$project_dir"
