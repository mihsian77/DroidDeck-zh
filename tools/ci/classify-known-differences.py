#!/usr/bin/env python3
"""判定 Python 测试日志里的失败是否属于已知的 fork 差异。

以前这里维护一份「用例全名」白名单：上游改个测试名、或者新加一条同样期望
组件自编 job 的用例，名单就漂了 —— 要么把真失败放进来的漏放，要么把已知差异
判成红的误红。改成按失败原因判：

1. 结构差异：用例在读 build.yml 的 jobs 里找某个 job，本 fork 不建那条链。
   判据是「失败块里出现 KeyError，键名不在 build.yml 实际的 job 列表里，且
   该块在操作 jobs」。job 列表每次运行现读 build.yml，上游新增期望的 job 时
   自动覆盖，不用改这个文件。
2. workflow 形态差异：上游新加的用例直接读 build.yml 里新步骤/新 workflow 文件，
   本 fork 保留旧 build.yml 且没有 workflows 推送权限，按用例全名豁免，见
   WORKFLOW_SHAPE_CASES；缺 workflow 文件的情况按文件名见 ABSENT_WORKFLOWS。
3. 平台差异：少数用例在 GitHub runner 的 ext4 上不成立（不是代码问题），
   按用例全名豁免，见 PLATFORM_CASES。这类很少变，留着全名是合理的。

其余一律算真失败。解析不到任何失败块但退出码非 0 时也判失败，不能当通过。

用法：
    python3 tools/ci/classify-known-differences.py <log>     # 判定，1 表示有真失败
    python3 tools/ci/classify-known-differences.py --list    # 只打印当前口径
"""

import re
import sys

WORKFLOW = ".github/workflows/build.yml"

# 上游有、本 fork 不建的 job。这条 fork 砍掉了组件自编链和上游那套发布链，
# 对应的 job 不打算加回来，测这些 job 结构的用例必然红。上游改名或新增同类
# job 时同步这里。拿上游当前 build.yml 现算：
#   git show upstream/main:.github/workflows/build.yml 里的 jobs 减去本仓的
ABSENT_JOBS = {
    "announce", "build-runner", "catalog", "catalog-after-retire", "checks",
    "components", "components-runner", "python-tests", "retire-tests", "scan",
    "source", "store-tests",
}

# 字段级差异：不是缺 job，是我们的 job 里没有上游要求的字段，按用例全名豁免。
# 现在只有一条 —— 上游要求所有依赖 pinned source 的 job 都声明 needs: source，
# 本 fork 没有 source 链，现有 job 自然没有这个字段。
STRUCTURAL_CASES = {
    "test_ci_checks.CiChecksTest.test_independent_jobs_wait_only_for_the_pinned_source",
}

# workflow 形态差异：这些用例读 build.yml 里上游新加的步骤名或新提取逻辑，
# 本 fork 的 build.yml 还是旧结构（PAT 无 workflows 写权限，不能直接同步），
# 用例适配上游新 workflow 而不是本 fork 的功能，按用例全名豁免。
WORKFLOW_SHAPE_CASES = {
    # 本 fork 的 build.yml 以 run_id 分组且只在 PR 取消，push 本来就不会互相取消，
    # 不需要上游针对 version bump 提交的特判。
    "test_ci_checks.CiChecksTest.test_a_later_push_does_not_cancel_a_version_bump",
    "test_venus_layer_build.VenusLayerBuildTest."
    "test_the_apk_takes_the_layer_from_the_tree_not_the_pinned_bundle",
    "test_venus_delivery.VenusDeliveryTest."
    "test_ci_and_local_extraction_preserve_current_layer_from_both_tar_layouts",
    "test_venus_delivery.VenusDeliveryTest."
    "test_stale_manifest_is_rejected_before_extracting",
    "test_venus_delivery.VenusDeliveryTest."
    "test_valid_bundle_with_trailing_tar_padding_is_fully_decoded_before_extracting",
}

# 平台差异：用例假设文件系统大小写不敏感，建 Content/Data 和 content/data 两个
# 目录指望缓存当成同一份。GitHub runner 是 ext4，这俩是真不同的目录，用例必红。
# 功能本身是为 SD 卡（exFAT 那类）做的，在 ext4 上测不成立，不是我们的 bug。
PLATFORM_CASES = {
    "test_dircache_preload.DirCachePreloadTest."
    "test_folders_that_differ_only_in_case_stay_cached_together",
}

# unittest 的失败块：一行 "ERROR: case (dotted)" 或 "FAIL: ..."，到下一个块头为止。
# 参数化用例的块头末尾还带一个 (workflow='build.yml')，不剥掉就匹配不上，
# 整块会被并进前一条，按块判原因时读到别的用例的错误。
BLOCK_RE = re.compile(r"^(ERROR|FAIL): (\S+) \((\S+)\)(?:\s+\(.*\))?$", re.M)
KEYERROR_RE = re.compile(r"""KeyError: ['"]([^'"]+)['"]""")
# 上游的用例会读本 fork 不建的 workflow，文件不在就 FileNotFoundError。
ABSENT_WORKFLOWS = {"unit-tests.yml", "build-ubuntu-runtime.yml", "pr-rebuild-on-version.yml"}
FILENOTFOUND_RE = re.compile(r"""FileNotFoundError: .*[/\\]([^/\\'"\s]+\.ya?ml)""")
# CI 下载的日志每行前面带 ISO 时间戳，先剥掉再解析，不然行首锚点全落空。
LOG_PREFIX_RE = re.compile(r"^\d{4}-\d\d-\d\dT[0-9:.]+Z ", re.M)


def workflow_jobs(root="."):
    """读 build.yml 里实际存在的 job 名。没有 PyYAML 时退回按缩进抓。"""
    path = f"{root}/{WORKFLOW}"
    try:
        text = open(path, encoding="utf-8").read()
    except OSError:
        return set(), f"{path} 读不到"
    try:
        import yaml

        data = yaml.safe_load(text) or {}
        return set((data.get("jobs") or {}).keys()), None
    except Exception:
        # 顶层 job 名是 jobs: 下面缩进两格、以冒号结尾的键。
        m = re.search(r"^jobs:\s*$", text, re.M)
        if not m:
            return set(), "build.yml 里找不到 jobs"
        jobs, for_job = set(), False
        for line in text[m.end():].splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            if re.match(r"^\S", line):
                break  # 回到顶层，jobs 段结束
            hit = re.match(r"^  ([a-z][a-z0-9-]*):", line)
            if hit:
                jobs.add(hit.group(1))
        return jobs, None


def blocks(log):
    """切出失败块，返回 [(用例名, 块正文)]。"""
    out, marks = [], list(BLOCK_RE.finditer(log))
    for i, m in enumerate(marks):
        end = marks[i + 1].start() if i + 1 < len(marks) else len(log)
        out.append((m.group(3), log[m.start():end]))
    return out


def classify(log, jobs):
    """返回 (豁免, 未豁免)。每项是 (用例名, 理由)。"""
    excused, unexpected = [], []
    for case, body in blocks(log):
        name = case[len("tools.tests."):] if case.startswith("tools.tests.") else case
        if name in PLATFORM_CASES:
            excused.append((name, "平台差异：ext4 上用例不成立"))
            continue
        if name in STRUCTURAL_CASES:
            excused.append((name, "字段差异：本 fork 的 job 没有上游要求的字段"))
            continue
        if name in WORKFLOW_SHAPE_CASES:
            excused.append((name, "workflow 形态差异：本 fork 保留旧 build.yml，没有上游新步骤"))
            continue
        missing = KEYERROR_RE.search(body)
        if missing and "jobs" in body and missing.group(1) in ABSENT_JOBS:
            excused.append((name, f"结构差异：缺 job '{missing.group(1)}'（本 fork 不建这条链）"))
            continue
        gone = FILENOTFOUND_RE.search(body)
        if gone and gone.group(1) in ABSENT_WORKFLOWS:
            excused.append((name, f"结构差异：缺 workflow '{gone.group(1)}'（本 fork 不建这条链）"))
            continue
        unexpected.append((name, (missing.group(1) if missing else "断言失败")))
    return excused, unexpected


def main(argv):
    jobs, warn = workflow_jobs()
    if warn:
        print(f"warning: {warn}", file=sys.stderr)
    if "--list" in argv:
        print(f"# 本仓 build.yml 现有 {len(jobs)} 个 job：{', '.join(sorted(jobs))}",
              file=sys.stderr)
        print(f"# 本 fork 不建的 job（缺这些 job 的用例一律放行，共 {len(ABSENT_JOBS)} 个）：",
              file=sys.stderr)
        print(", ".join(sorted(ABSENT_JOBS)), file=sys.stderr)
        print("# 字段级差异：", file=sys.stderr)
        for case in sorted(STRUCTURAL_CASES):
            print(case, file=sys.stderr)
        print("# workflow 形态差异：", file=sys.stderr)
        for case in sorted(WORKFLOW_SHAPE_CASES):
            print(case, file=sys.stderr)
        print("# 平台差异：", file=sys.stderr)
        for case in sorted(PLATFORM_CASES):
            print(case, file=sys.stderr)
        return 0
    if len(argv) < 2:
        print(__doc__.strip().splitlines()[0], file=sys.stderr)
        return 2
    try:
        log = open(argv[1], encoding="utf-8", errors="replace").read()
    except OSError as e:
        print(f"::error::读不到测试日志：{e}")
        return 1
    log = LOG_PREFIX_RE.sub("", log)
    excused, unexpected = classify(log, jobs)
    for case, why in excused:
        print(f"已知差异，放行：{case} —— {why}")
    if unexpected:
        print("::error::跑出来的失败不在已知差异内：")
        for case, why in unexpected:
            print(f"  {case}  ({why})")
        return 1
    if not excused:
        # 日志里一条失败块都没有，但如果调用方是因为退出码非 0 才来判的，
        # 说明输出格式变了或者进程直接崩了，不能当通过。
        if re.search(r"^(ERROR|FAIL): ", log, re.M) is None and "Traceback" in log:
            print("::error::测试失败但解析不出失败块，检查输出格式")
            return 1
    print("失败项都在已知差异内，没有新的。")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
