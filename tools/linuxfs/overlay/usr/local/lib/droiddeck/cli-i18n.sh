# shellcheck shell=sh
# 容器内 CLI 共用的中英文切换。只根据 LANG/LC_ALL 判断，
# 未设置中文环境时保持英文输出，避免影响依赖日志文本的脚本。
_dd_i18n_lang="${LC_ALL:-${LC_MESSAGES:-${LANG:-}}}"
case "$_dd_i18n_lang" in
  zh*|*zh_CN*|*zh_TW*|*zh_HK*) _dd_i18n_zh=1 ;;
  *) _dd_i18n_zh=0 ;;
esac
dd_t() {
  if [ "$_dd_i18n_zh" = 1 ]; then
    printf '%s' "$3"
  else
    printf '%s' "$2"
  fi
}
