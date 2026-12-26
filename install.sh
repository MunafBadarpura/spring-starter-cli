#!/bin/sh
set -eu
src=$(CDPATH='' cd -P "$(dirname "$0")" && pwd)
bin="$HOME/.sb/bin"
line='export PATH="$HOME/.sb/bin:$PATH" # spring-starter-cli'
case "${1:-}" in
  --uninstall)
    for file in "$HOME/.profile" "$HOME/.bash_profile" "$HOME/.bashrc" "$HOME/.zshrc"; do
      if [ -f "$file" ] && grep -Fqx "$line" "$file"; then
        tmp=$(mktemp)
        awk -v matchline="$line" '$0 != matchline' "$file" > "$tmp"
        cat "$tmp" > "$file"
        rm -f "$tmp"
      fi
    done
    if [ -f "$bin/.spring-starter" ]; then
      rm -f "$bin/sb" "$bin/sb.jar" "$bin/uninstall.sh" "$bin/.spring-starter"
    fi
    echo 'Uninstalled. Restart your shell. Project backups were kept.'
    exit 0 ;;
  ''|--no-profile) ;;
  *) echo 'Usage: sh install.sh [--no-profile | --uninstall]' >&2; exit 2 ;;
esac
(cd "$src" && if command -v sha256sum >/dev/null; then sha256sum -c SHA256SUMS; else shasum -a 256 -c SHA256SUMS; fi)
sh "$src/bin/sb" --version || { echo 'Check your JDK (17+).' >&2; exit 1; }
mkdir -p "$bin"
if [ ! -f "$bin/.spring-starter" ]; then
  for name in sb sb.jar uninstall.sh; do
    if [ -e "$bin/$name" ] || [ -L "$bin/$name" ]; then echo "File already exists: $bin/$name" >&2; exit 1; fi
  done
fi
stage=$(mktemp -d "$bin/.stage.XXXXXX")
trap 'rm -f "$stage/sb" "$stage/sb.jar" "$stage/uninstall.sh"; rmdir "$stage"' EXIT
cp "$src/bin/sb" "$src/bin/sb.jar" "$stage/"
cp "$src/install.sh" "$stage/uninstall.sh"
chmod 755 "$stage/sb"
touch "$bin/.spring-starter"
for name in sb.jar sb uninstall.sh; do mv -f "$stage/$name" "$bin/$name"; done
if [ "${1:-}" != --no-profile ]; then
  case "${SHELL:-}" in
    */zsh) set -- "$HOME/.zshrc" ;;
    */bash)
      login="$HOME/.profile"
      if [ -f "$HOME/.bash_profile" ]; then login="$HOME/.bash_profile"; fi
      set -- "$HOME/.bashrc" "$login" ;;
    *) set -- "$HOME/.profile" ;;
  esac
  for file do
    if ! grep -Fqx "$line" "$file" 2>/dev/null; then
      if [ -s "$file" ] && [ -n "$(tail -c 1 "$file")" ]; then printf '\n' >> "$file"; fi
      printf '%s\n' "$line" >> "$file"
    fi
  done
fi
echo 'Installed. For this terminal run:'
echo 'export PATH="$HOME/.sb/bin:$PATH"'
echo 'sb help'
