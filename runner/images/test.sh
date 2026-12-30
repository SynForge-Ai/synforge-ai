#!/usr/bin/env bash
# Builds the sandbox images and checks that each works under sandbox limits.
# /tmp must allow exec: Java tools such as Maven load native libraries from it.
# Usage: runner/images/test.sh [node|java|python ...]
set -euo pipefail
cd "$(dirname "$0")"

common='
  set -eu
  [ "$(id -u)" = 10001 ]
  if touch /var/tmp/probe 2>/dev/null; then echo "The root file system is writable"; exit 1; fi
  touch /tmp/probe "$HOME/probe" probe
  git init -q . && git add probe
  [ "$(git diff --cached --name-only)" = probe ]
'

declare -A stack=(
  [node]='npm --version >/dev/null
    echo "require(\"node:test\")(\"ok\", () => {})" > a.test.js
    node --test >/dev/null'
  [java]='mvn -v >/dev/null
    [ -z "$MAVEN_CONFIG" ]
    echo "class A { public static void main(String[] a) { System.out.print(1 + 1); } }" > A.java
    javac A.java && [ "$(java A)" = 2 ]'
  [python]='python -m venv .venv
    .venv/bin/pip --version >/dev/null
    printf "import unittest\nclass T(unittest.TestCase):\n    def test_ok(self): pass\n" > test_a.py
    .venv/bin/python -m unittest -q 2>/dev/null'
)

[ $# -gt 0 ] || set -- node java python
for name in "$@"; do
  image="synforge/sandbox-$name:dev"
  docker build -q -t "$image" "$name" >/dev/null
  docker run --rm --init --read-only --network none --cap-drop ALL --security-opt no-new-privileges \
    --memory 1g --cpus 1 --pids-limit 256 \
    --tmpfs /tmp:mode=1777,exec \
    --tmpfs /home/sandbox:uid=10001,gid=10001 \
    --tmpfs /workspace:uid=10001,gid=10001,exec \
    "$image" bash -c "$common ${stack[$name]}"
  echo "$name: ok"
done
