#!/usr/bin/env bash
# Applies the removal set to a Lettuce checkout, by rule (so it also works on a newer `main`).
# Nothing is committed: deletions are staged, the docs edit stays in the working tree.
#
# usage: trim.sh <lettuce-checkout>
#
# Stops (exit 2) whenever it meets something the guideline classifies as "needs a decision":
# unexpected types in the package, extra test classes in the test package, or any reference
# that survives the mechanical removals.
set -euo pipefail
DIR="${1:?usage: trim.sh <lettuce-checkout>}"
cd "$DIR"

PKG=src/main/java/io/lettuce/core/support/caching
TEST_PKG=src/test/java/io/lettuce/core/support/caching
EXPECTED="CacheAccessor CacheFrontend ClientSideCaching DefaultRedisCache MapCacheAccessor RedisCache"
REFS='io\.lettuce\.core\.support\.caching|support/caching|\b(ClientSideCaching|CacheFrontend|CacheAccessor|MapCacheAccessor|DefaultRedisCache|RedisCache)\b|ClientsideCaching'

stop() { echo "NEEDS A DECISION: $*" >&2; exit 2; }

[ -d "$PKG" ] || stop "$PKG does not exist in this checkout"
actual="$(ls "$PKG" | sed 's/\.java$//' | sort | tr '\n' ' ' | sed 's/ $//')"
[ "$actual" = "$EXPECTED" ] || stop "package content differs. expected: [$EXPECTED] found: [$actual]"

# 1. the six types
git rm -q -r "$PKG"
echo "removed  $PKG/ (6 types)"

# 2. the test class for them. Decision 1 (lettuce/removal-log.md): delete the whole class,
#    including its two raw CLIENT TRACKING tests.
if [ -d "$TEST_PKG" ]; then
  others="$(ls "$TEST_PKG" | grep -v '^ClientsideCachingIntegrationTests\.java$' || true)"
  [ -z "$others" ] || stop "unexpected test classes in $TEST_PKG: $others"
  git rm -q -r "$TEST_PKG"
  echo "removed  $TEST_PKG/ClientsideCachingIntegrationTests.java"
fi

# 3. docs: single-line list items that name the package
for f in $(git grep -l -I 'io\.lettuce\.core\.support\.caching' -- docs README.md 2>/dev/null || true); do
  bad="$(grep -n 'io\.lettuce\.core\.support\.caching' "$f" | grep -v -E '^[0-9]+:- ' || true)"
  [ -z "$bad" ] || stop "$f mentions the package outside a one-line list item: $bad"
  n="$(grep -c 'io\.lettuce\.core\.support\.caching' "$f")"
  sed -i.bak '/io\.lettuce\.core\.support\.caching/d' "$f" && rm -f "$f.bak"
  echo "edited   $f ($n list item(s) removed)"
done

# 4. nothing may be left
left="$(git grep -n -I -E "$REFS" -- . ':!pom.xml' || true)"
[ -z "$left" ] || stop "references remain after the mechanical removals:
$left"
echo "verified 0 references to the removed types remain"
