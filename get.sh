#!/bin/sh
set -eu
(
  tmp=$(mktemp -d)
  trap 'rm -rf "$tmp"' EXIT
  cd "$tmp"
  curl -fsSL --retry 3 --proto '=https' --proto-redir '=https' 'https://github.com/MunafBadarpura/spring-starter-cli/releases/download/v@VERSION@/sb-@VERSION@.zip' -o sb.zip
  if command -v sha256sum >/dev/null; then
    actual=$(sha256sum sb.zip)
  else
    actual=$(shasum -a 256 sb.zip)
  fi
  [ "${actual%% *}" = '@SHA256@' ] || { echo 'Release checksum mismatch' >&2; exit 1; }
  unzip -q sb.zip
  sh sb-@VERSION@/install.sh
)
