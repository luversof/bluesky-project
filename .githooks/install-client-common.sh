#!/bin/sh
# bluesky-client-common 이 바뀌면 ~/.m2 에 설치한다. 게이트를 -am 없이 시험하면 ~/.m2 의 jar 를 쓰는데,
# 옛 jar 가 남아 EurekaReRegisterTest 가 실패했다(2026-12-18). post-commit · post-merge · post-checkout 이 부른다.
# 이 폴더를 쓰려면 PC 마다 한 번: git config core.hooksPath .githooks
# 사용: install-client-common.sh <이전 커밋> <새 커밋>
[ -n "$1" ] && [ -n "$2" ] || exit 0
git diff --quiet "$1" "$2" -- bluesky-parent/bluesky-client/bluesky-client-common && exit 0
command -v mvn >/dev/null 2>&1 || { echo "[hook] mvn 이 없어 bluesky-client-common 을 설치하지 못했다" >&2; exit 0; }
echo "[hook] bluesky-client-common 이 바뀌어 ~/.m2 에 설치한다"
cd "$(git rev-parse --show-toplevel)/bluesky-parent" &&
	mvn -q install -pl bluesky-client/bluesky-client-common -am -DskipTests >/dev/null 2>&1 &&
	echo "[hook] bluesky-client-common 설치 끝" ||
	echo "[hook] bluesky-client-common 설치 실패 - 직접 실행: cd bluesky-parent && mvn install -pl bluesky-client/bluesky-client-common -am -DskipTests" >&2
exit 0
