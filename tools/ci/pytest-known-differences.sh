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
