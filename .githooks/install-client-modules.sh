#!/bin/sh
# bluesky-client-common · bluesky-client-user 가 바뀌면 바뀐 모듈을 ~/.m2 에 설치한다. 모듈을 -am 없이 시험하면 ~/.m2 의 jar 를
# 쓰는데, 옛 client-common jar 가 남아 게이트의 EurekaReRegisterTest 가 실패했다(2026-12-18). post-commit · post-merge · post-checkout 이 부른다.
# 이 폴더를 쓰려면 PC 마다 한 번: git config core.hooksPath .githooks
# 사용: install-client-modules.sh <이전 커밋> <새 커밋>
[ -n "$1" ] && [ -n "$2" ] || exit 0
modules=""
for m in bluesky-client-common bluesky-client-user; do
	git diff --quiet "$1" "$2" -- "bluesky-parent/bluesky-client/$m" || modules="$modules${modules:+,}bluesky-client/$m"
done
[ -n "$modules" ] || exit 0
command -v mvn >/dev/null 2>&1 || { echo "[hook] mvn 이 없어 $modules 을 설치하지 못했다" >&2; exit 0; }
echo "[hook] $modules 이 바뀌어 ~/.m2 에 설치한다"
cd "$(git rev-parse --show-toplevel)/bluesky-parent" &&
	mvn -q install -pl "$modules" -am -DskipTests >/dev/null 2>&1 &&
	echo "[hook] 설치 끝" ||
	echo "[hook] 설치 실패 - 직접 실행: cd bluesky-parent && mvn install -pl $modules -am -DskipTests" >&2
exit 0
