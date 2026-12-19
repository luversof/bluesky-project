#!/bin/sh
# bluesky-parent 안에서 바뀐 모듈을 ~/.m2 에 설치한다. 모듈을 -am 없이 시험하면 다른 모듈은 ~/.m2 의 jar 를 쓰는데,
# 옛 client-common jar 가 남아 게이트의 EurekaReRegisterTest 가 실패했다(2026-12-18). post-commit · post-merge · post-checkout 이 부른다.
# 모듈 목록을 두지 않고 바뀐 파일마다 가장 가까운 pom.xml 의 모듈을 고른다 - 공통 모듈이 새로 생겨도 고칠 곳이 없다.
# 전체를 install 하면 1분 35초라(실측 2026-12-18) 바뀐 것만 한다. jib 은 install 에서 이미지를 k8s 안쪽 주소로 올리려다 실패해 끈다.
# 이 폴더를 쓰려면 PC 마다 한 번: git config core.hooksPath .githooks
# 사용: install-changed-modules.sh <이전 커밋> <새 커밋>
[ -n "$1" ] && [ -n "$2" ] || exit 0
cd "$(git rev-parse --show-toplevel)/bluesky-parent" || exit 0
# 디렉터리를 먼저 추린 뒤 pom.xml 이 나올 때까지 올라간다. dirname 대신 셸 치환이라 파일 수만큼 프로세스를 띄우지 않는다.
modules=$(git diff --name-only --relative "$1" "$2" | while read -r f; do
	case $f in */*) echo "${f%/*}" ;; *) echo . ;; esac
done | sort -u | while read -r d; do
	while [ "$d" != . ] && [ ! -f "$d/pom.xml" ]; do case $d in */*) d=${d%/*} ;; *) d=. ;; esac; done
	[ -f "$d/pom.xml" ] || continue
	# 다른 모듈이 쓰지 않는 앱(gate 등)은 설치해도 읽는 곳이 없다 - 커밋마다 40초를 기다리기만 했다(2026-12-19).
	# 루트 pom 의 버전 목록은 쓰는 것이 아니라 세지 않는다
	git grep -q "<artifactId>${d##*/}</artifactId>" -- '*pom.xml' ":!$d/pom.xml" ':!pom.xml' || [ "$d" = . ] || continue
	echo "$d"
done | sort -u | paste -sd, -)
[ -n "$modules" ] || exit 0
command -v mvn >/dev/null 2>&1 || { echo "[hook] mvn 이 없어 $modules 을 설치하지 못했다" >&2; exit 0; }
args="install -pl $modules -am -DskipTests -Djib.skip=true"
echo "[hook] $modules 이 바뀌어 ~/.m2 에 설치한다"
mvn -q $args >/dev/null 2>&1 && echo "[hook] 설치 끝" || echo "[hook] 설치 실패 - 직접 실행: cd bluesky-parent && mvn $args" >&2
exit 0
