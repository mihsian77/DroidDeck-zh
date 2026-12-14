#!/usr/bin/env bash
# 跑全部 Python 检查，只放过已知的 fork 差异，其余失败一律红。
#
# 判定逻辑在 tools/ci/classify-known-differences.py 里，本地 tools/pre_pr.sh
# 调同一个脚本，两边同一份口径。这里以前维护的是用例全名白名单：
# 上游改个测试名、或者新加一条同样期望组件自编 job 的用例，名单就漂了，
# 结果要么漏放真失败、要么把已知差异判成红的。现在改成按失败原因判 ——
# 缺的是哪个 job，对照 build.yml 里现读的 job 列表。
set -uo pipefail
cd "$(dirname "$0")/../.."

# native hook 的两个模块要求真 aarch64 环境（binfmt 注册且带 glibc loader）。
# 本 fork 没有上游那条 ARM64 原生 job，x86 runner 上是半配置状态，跑起来必挂。
# 上游在 build.yml 里给 python 检查步骤设这个变量跳过它们，我们的 workflow 不便
# 改（没有 workflows 推送权限），在这里补同一个开关。
export PYTHON_TEST_NATIVE_HOOKS="${PYTHON_TEST_NATIVE_HOOKS:-1}"

# LSE 模拟用例（tools/tests/test_lse_emu.py）要一套 aarch64 交叉工具链才能跑：
# aarch64-linux-gnu-gcc、libc6-dev-arm64-cross 提供的 /usr/aarch64-linux-gnu、
# qemu-aarch64。上游在 build.yml 的依赖步骤里一并装，本 fork 的 workflow 还是旧版，
# 没有 workflows 推送权限改不了那一步，跑测试前在这里补。CI 变量没设就不装，
# 用例自己会 SkipTest。
if [ "${CI:-}" = "true" ] &&
  { ! command -v aarch64-linux-gnu-gcc >/dev/null || ! command -v qemu-aarch64 >/dev/null || [ ! -d /usr/aarch64-linux-gnu ]; }; then
  bash tools/ci/install-ubuntu-packages.sh \
    gcc-aarch64-linux-gnu libc6-dev-arm64-cross qemu-user ||
    echo "::error::装不上 aarch64 交叉工具链，test_lse_emu 会红"
fi

# --list 只打印当前口径，给 tools/pre_pr.sh 用。
if [ "${1:-}" = "--list" ]; then
  exec python3 tools/ci/classify-known-differences.py --list
fi

log=$(mktemp)
trap 'rm -f "$log"' EXIT

set +e
bash tools/ci/run-python-tests.sh 2>&1 | tee "$log"
set -e

exec python3 tools/ci/classify-known-differences.py "$log"
