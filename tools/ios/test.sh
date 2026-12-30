#!/bin/bash
# Runs all tests on an iPhone simulator, in three groups at once (two of them are most of the work). First: ./gradlew -p ios linkReleaseTestIosSimulatorArm64
set -u
cd "$(dirname "$0")/../.."
exe=$PWD/ios/build/bin/iosSimulatorArm64/releaseTest/test.kexe
logs=ios/build/test-logs; rm -rf "$logs"; mkdir -p "$logs"
phone=$(xcrun simctl list devices available | grep -m1 -oE 'iPhone 1[5-9][^(]*\([0-9A-F-]{36}\)' | grep -oE '[0-9A-F-]{36}')
xcrun simctl boot "$phone"; xcrun simctl bootstatus "$phone" > /dev/null || exit 1
export SIMCTL_CHILD_SPEAKO_APP=$PWD/app # the tests read lessons by paths relative to app/, as on Android

app=com.multilingo.app
one="$app.CrosswordTest.noLessonAsksMoreThanOneCrossword"
two="$app.CrosswordTest.*:$app.AnswerRivalsTest.*"
real="*theWebsitesAccountOnTheRealFirebase" # needs the real test account
run() { xcrun simctl spawn "$phone" "$exe" --ktest_logger=GTEST "--ktest_filter=$2" > "$logs/$1.txt" 2>&1; }
run 1 "$one" & a=$!
run 2 "$two-$one" & b=$!
run 3 "*-$two:$real" & c=$!
bad=0; for p in $a $b $c; do wait "$p" || bad=1; done

passed=$(cat "$logs"/*.txt | grep -c '\[ *OK *\]'); failed=$(cat "$logs"/*.txt | grep '\[ *FAILED *\] .*(' | sort -u | wc -l)
echo "passed $passed, failed $((failed))"
[ $bad = 0 ] || for f in "$logs"/*.txt; do echo "== $f"; grep -A12 -E 'FAILED|rror:|xception' "$f" | head -150; tail -5 "$f"; done
# A group that silently ran nothing is a failure too.
[ $bad = 0 ] && [ "$passed" -gt 200 ]
