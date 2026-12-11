#!/usr/bin/env bash
# 테스트·린트용 jar를 lib/dev/에 내려받습니다. 버전은 THIRD_PARTY_LICENSES.md와 같습니다.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p lib/dev
cd lib/dev

MC=https://repo1.maven.org/maven2
fetch() { # $1=url $2=파일명
  if [ ! -s "$2" ]; then
    echo "받는 중: $2"
    curl -fsSL -o "$2.part" "$1" && mv "$2.part" "$2"
  fi
}

fetch $MC/org/junit/platform/junit-platform-console-standalone/1.14.5/junit-platform-console-standalone-1.14.5.jar junit-platform-console-standalone-1.14.5.jar
fetch $MC/com/tngtech/archunit/archunit/1.5.1/archunit-1.5.1.jar archunit-1.5.1.jar
fetch $MC/com/tngtech/archunit/archunit-junit5-api/1.5.1/archunit-junit5-api-1.5.1.jar archunit-junit5-api-1.5.1.jar
fetch $MC/com/tngtech/archunit/archunit-junit5-engine/1.5.1/archunit-junit5-engine-1.5.1.jar archunit-junit5-engine-1.5.1.jar
fetch $MC/com/tngtech/archunit/archunit-junit5-engine-api/1.5.1/archunit-junit5-engine-api-1.5.1.jar archunit-junit5-engine-api-1.5.1.jar
fetch $MC/org/slf4j/slf4j-api/2.0.19/slf4j-api-2.0.19.jar slf4j-api-2.0.19.jar
fetch https://github.com/google/google-java-format/releases/download/v2.0.0/google-java-format-2.0.0-all-deps.jar google-java-format-2.0.0-all-deps.jar
fetch https://github.com/checkstyle/checkstyle/releases/download/checkstyle-14.5.0/checkstyle-14.5.0-all.jar checkstyle-14.5.0-all.jar

if [ ! -d pmd ]; then
  fetch https://github.com/pmd/pmd/releases/download/pmd_releases/7.30.0/pmd-dist-7.30.0-bin.zip pmd-dist-7.30.0-bin.zip
  unzip -q pmd-dist-7.30.0-bin.zip && mv pmd-bin-7.30.0 pmd && rm pmd-dist-7.30.0-bin.zip
fi
echo "lib/dev 준비 완료"
