#!/bin/sh
# bluesky-parent 안에서 바뀐 모듈을 ~/.m2 에 설치한다. 모듈을 -am 없이 시험하면 다른 모듈은 ~/.m2 의 jar 를 쓰는데,
# 옛 client-common jar 가 남아 게이트의 EurekaReRegisterTest 가 실패했다(2026-12-18). post-commit · post-merge · post-checkout 이 부른다.
# 모듈 목록을 두지 않고 바뀐 파일마다 가장 가까운 pom.xml 의 모듈을 고른다 - 공통 모듈이 새로 생겨도 고칠 곳이 없다.
# 전체를 install 하면 1분 35초라(실측 2026-12-18) 바뀐 것만 한다. jib 은 install 에서 이미지를 k8s 안쪽 주소로 올리려다 실패해 끈다.
# 이 폴더를 쓰려면 PC 마다 한 번: git config core.hooksPath .githooks
# 사용: install-changed-modules.sh <이전 커밋> <새 커밋>
[ -n "$1" ] && [ -n "$2" ] || exit 0
top=$(git rev-parse --show-toplevel)
modules=$(git diff --name-only "$1" "$2" -- bluesky-parent | while read -r f; do
	d=$(dirname "$f")
	while [ "$d" != "." ] && [ ! -f "$top/$d/pom.xml" ]; do d=$(dirname "$d"); done
	[ "$d" = "." ] || echo "${d#bluesky-parent}"
done | sort -u | sed 's#^/##; s#^$#.#' | paste -sd, -)
[ -n "$modules" ] || exit 0
command -v mvn >/dev/null 2>&1 || { echo "[hook] mvn 이 없어 $modules 을 설치하지 못했다" >&2; exit 0; }
echo "[hook] $modules 이 바뀌어 ~/.m2 에 설치한다"
cd "$top/bluesky-parent" &&
	mvn -q install -pl "$modules" -am -DskipTests -Djib.skip=true >/dev/null 2>&1 &&
	echo "[hook] 설치 끝" ||
	echo "[hook] 설치 실패 - 직접 실행: cd bluesky-parent && mvn install -pl $modules -am -DskipTests -Djib.skip=true" >&2
exit 0
