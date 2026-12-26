#!/bin/sh
set -eu
mkdir -p build
HOME=$(mktemp -d "$PWD/build/test install.XXXXXX")
export HOME
export SHELL=/bin/bash
unzip -q "$1" -d "$HOME"
cd "$HOME"/sb-*
printf '%s\n' '# existing settings' > "$HOME/.bashrc"
sh install.sh
sh install.sh
test "$(grep -c spring-starter-cli "$HOME/.bashrc")" = 1
. "$HOME/.bashrc"
cd "$HOME"
test "$(command -v sb)" = "$HOME/.sb/bin/sb"
sb --version
sh "$HOME/.sb/bin/uninstall.sh" --uninstall
test ! -e "$HOME/.sb/bin/sb.jar"
test "$(cat "$HOME/.bashrc")" = '# existing settings'
export SHELL=/bin/zsh
sh "$HOME"/sb-*/install.sh
grep -q spring-starter-cli "$HOME/.zshrc"
sh "$HOME/.sb/bin/uninstall.sh" --uninstall
test ! -s "$HOME/.zshrc"
echo 'Unix package checks passed'
