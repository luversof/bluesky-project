#!/usr/bin/env sh
# 가계부 OWNER 규칙 TLA+ 검사. 사용: sh run.sh [설정 이름...]
#   설정 없이: BookOwner(약속 전체).
# 각 설정의 TLC 전체 출력은 <설정>.out 에 남는다(gitignore).
set -u
cd "$(dirname "$0")"
JAR="${TLA2TOOLS:-$HOME/tools/tla/tla2tools-1.7.4.jar}"
if [ ! -f "$JAR" ]; then
  echo "TLC 없음: $JAR"
  echo "받기: https://github.com/tlaplus/tlaplus/releases/download/v1.7.4/tla2tools.jar"
  echo "sha256 936a262061c914694dfd669a543be24573c45d5aa0ff20a8b96b23d01e050e88"
  exit 2
fi
for c in ${@:-BookOwner}; do
  echo "== $c"
  meta="$(mktemp -d)"
  java -XX:+UseParallelGC -cp "$JAR" tlc2.TLC -config "$c.cfg" -workers auto -metadir "$meta" -cleanup BookOwner.tla > "$c.out" 2>&1
  echo "exit $?"
  rm -rf "$meta"
  grep -E '^(Error|State [0-9]+:)|is violated|states generated, |No error has been found|^/\\ (committed|pc|req) ' "$c.out"
done
