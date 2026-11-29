#!/usr/bin/env bash
# Compiles the resource XML with aapt2 so escaping mistakes surface before a push.
#
# The errors that stop :app:mergeReleaseResources (a literal % inside a string, an
# unescaped apostrophe) are reported by aapt2 in about two seconds. A CI build that
# finds them instead costs a full round trip. aapt2 here is the same compiler Gradle
# invokes, so agreeing with CI is the point.
#
#   tools/ci/check-resources.sh
#   RES_DIR=some/other/res tools/ci/check-resources.sh
#   AAPT2=/path/to/aapt2 tools/ci/check-resources.sh
#
# Exit codes: 0 clean, 1 aapt2 rejected the resources, 2 no aapt2 to run.
set -uo pipefail
repo_root=$(CDPATH= cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)
cd "${repo_root}" || exit 2

res_dir=${RES_DIR:-app/src/main/res}
if [[ ! -d "${res_dir}" ]]; then
    echo "check-resources: no such resource directory: ${res_dir}" >&2
    exit 2
fi

find_aapt2() {
    if [[ -n "${AAPT2:-}" ]]; then printf '%s\n' "${AAPT2}"; return; fi
    local sdk_root=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-${HOME}/android-sdk}}
    local build_tools
    build_tools=$(ls -d "${sdk_root}"/build-tools/* 2>/dev/null | sort -V | tail -1)
    if [[ -n "${build_tools}" && -x "${build_tools}/aapt2" ]]; then
        printf '%s\n' "${build_tools}/aapt2"
        return
    fi
    command -v aapt2 2>/dev/null | head -1
}

aapt2=$(find_aapt2)
if [[ -z "${aapt2}" ]]; then
    cat <<'EOF' >&2
check-resources: aapt2 not found, skipping.
Point AAPT2 at the binary, or set ANDROID_HOME to an SDK whose build-tools has one
(aapt2 ships inside build-tools/<version>/), or put aapt2 on PATH.
EOF
    exit 2
fi

work=$(mktemp -d)
trap 'rm -rf "${work}"' EXIT

# aapt2 compile writes nothing useful on success, so the log is the only evidence.
if ! "${aapt2}" compile --dir "${res_dir}" -o "${work}/res.zip" >"${work}/log" 2>&1; then
    echo "check-resources: aapt2 rejected ${res_dir}" >&2
    grep -E ": (error|warning):" "${work}/log" | head -20 >&2 || true
    echo "Full log: ${work}/log" >&2
    # Keep the log when it matters; deleting it is what the trap would otherwise do.
    trap - EXIT
    exit 1
fi

entries=$(unzip -Z1 "${work}/res.zip" 2>/dev/null | wc -l)
version=$("${aapt2}" version 2>&1 | head -1)
echo "ok: aapt2 compiled ${res_dir} (${entries} resource entries, ${version})"
