#!/bin/bash
# Starts versions of the test app on a Quest over adb, without anyone in the headset, and collects what happened.
#
#   ./questtest.sh 26.2 26.4.1        (1.21.11 26.1.2 26.2 26.3 26.4.1 by default)
#
# The headset has to be unlocked. The script never unlocks it, uninstalls anything or clears data.
# It adds one world, "QuestTest", to each version, and leaves the other worlds alone.
# Results: results-<date>/<version>/ next to this script, and a summary in results-<date>/summary.txt

ADB=${ADB:-adb}
APP=com.qcxr.qcxr.mojotest
FILES=/sdcard/Android/data/$APP/files
HERE=$(cd "$(dirname "$0")" && pwd)
STAMP=$(date +%H%M%S)
OUT=$HERE/results-$STAMP
PLAY_SECONDS=${PLAY_SECONDS:-120}
VERSIONS="$*"
[ -n "$VERSIONS" ] || VERSIONS="1.21.11 26.1.2 26.2 26.3 26.4.1"
mkdir -p "$OUT"

say() { echo "$(date +%H:%M:%S) $*" | tee -a "$OUT/summary.txt"; }
# adb reads from stdin, which would swallow the rest of a loop
sh_() { $ADB shell "$@" < /dev/null; }
locked() { sh_ dumpsys window | grep -q "isKeyguardShowing=true"; }
running() { [ -n "$(sh_ pidof $APP)" ]; }

finish() {
    sh_ am force-stop $APP
    sh_ am broadcast -a com.oculus.vrpowermanager.automation_disable > /dev/null
    say "The proximity sensor works normally again"
}

# Old logs would look like a result. They are kept on the headset
set_logs_aside() {
    sh_ "cd $GAME/logs 2>/dev/null && [ -f latest.log ] && mv latest.log questtest-$1-$STAMP.log; cd $FILES && [ -f latestlog.txt ] && mv latestlog.txt latestlog-$1-$STAMP.txt"
}

start() { # version, world or nothing
    $ADB logcat -c < /dev/null
    if [ -n "$2" ]; then
        sh_ am start -n $APP/pojlib.UnityPlayerActivity --es launchVersion "$1" --es openWorld "$2" > /dev/null
    else
        sh_ am start -n $APP/pojlib.UnityPlayerActivity --es launchVersion "$1" > /dev/null
    fi
}

# Waits until a pattern is in a file on the headset: file, pattern, seconds
wait_for() {
    local waited=0
    while [ $waited -lt "$3" ]; do
        sh_ "grep -qE '$2' $1 2>/dev/null" && return 0
        sleep 5
        waited=$((waited + 5))
        # The app needs a moment to start
        if [ $waited -gt 30 ] && ! running; then return 2; fi
    done
    return 1
}

if locked; then say "LOCKED. Unlock the headset first."; exit 1; fi
trap finish EXIT
sh_ am broadcast -a com.oculus.vrpowermanager.prox_close > /dev/null
sleep 3
if locked; then say "LOCKED after waking up. Unlock the headset first."; exit 1; fi

for V in $VERSIONS; do
    D=$OUT/$V
    GAME=$FILES/instances/$V
    mkdir -p "$D"
    sh_ am force-stop $APP
    sleep 2
    set_logs_aside "$V-before"

    if ! sh_ "grep -q '\"instanceName\": *\"$V\"' $FILES/instances.json"; then
        say "$V: installing"
        start "$V"
        # The first start of a version can only reach the title screen
        if ! wait_for "$GAME/logs/latest.log" "Sound engine started|Game took" 1200; then
            say "$V: FAILED while installing or in the first start"
        fi
        sleep 20
        $ADB exec-out screencap -p > "$D/first-start.png" < /dev/null
        sh_ cat $GAME/logs/latest.log > "$D/first-start-latest.log"
        sh_ cat $FILES/latestlog.txt > "$D/first-start-launcher.log"
        sh_ am force-stop $APP
        sleep 2
        set_logs_aside "$V-first-start"
    fi

    # The world, and no first-run screen that waits for a click
    case $V in 1.21.11|26.1.2) W=$V ;; *) W=26 ;; esac
    if ! sh_ "[ -f $GAME/saves/QuestTest/level.dat ]"; then
        rm -rf "$HERE/unpacked" && mkdir "$HERE/unpacked"
        tar -xzf "$HERE/world-$W.tar.gz" -C "$HERE/unpacked"
        sh_ "mkdir -p $GAME/saves"
        $ADB push "$HERE/unpacked/QuestTest" "$GAME/saves/" > /dev/null < /dev/null
        sh_ "chmod -R a+rwX $GAME/saves/QuestTest"
    fi
    sh_ "cd $GAME && if grep -q onboardAccessibility: options.txt; then sed 's/onboardAccessibility:true/onboardAccessibility:false/' options.txt > /data/local/tmp/options.txt; else (cat options.txt; echo; echo onboardAccessibility:false) > /data/local/tmp/options.txt; fi && cat /data/local/tmp/options.txt > options.txt"

    BEFORE=$(sh_ "stat -c %Y $GAME/saves/QuestTest/level.dat")
    T=$(date +%s)
    start "$V" QuestTest
    if wait_for "$GAME/logs/latest.log" "logged in with entity id" 420; then
        say "$V: in the world after $(($(date +%s) - T)) s"
        $ADB logcat -c < /dev/null
        sleep "$PLAY_SECONDS"
        if running; then
            $ADB exec-out screencap -p > "$D/world.png" < /dev/null
            $ADB logcat -d -s VrApi < /dev/null > "$D/vrapi.log"
            say "$V: $(grep -o 'FPS=[0-9]*/[0-9]*' "$D/vrapi.log" | sed 's/FPS=//' | awk -F/ \
                '{n++; s+=$1; if ($1 < $2 - 3) low++; if (min == "" || $1 + 0 < min) min = $1 + 0; max = $2}
                 END {if (n) printf "%.1f of %d FPS on average, lowest second %d, %d of %d seconds too slow", s / n, max, min, low, n; else print "no FPS lines from the headset"}')"

            # Close the app like the Quest menu does, and see if the world is saved
            TASK=$(sh_ am stack list | grep "$APP" | grep -o 'taskId=[0-9]*' | head -1 | cut -d= -f2)
            sh_ am stack remove "$TASK" > "$D/close.txt" 2>&1
            sleep 15
            sh_ cat $GAME/logs/latest.log > "$D/latest.log"
            AFTER=$(sh_ "stat -c %Y $GAME/saves/QuestTest/level.dat")
            say "$V: closed (task $TASK), all dimensions saved: $(grep -c 'All dimensions are saved' "$D/latest.log"), world file written: $([ "$AFTER" != "$BEFORE" ] && echo yes || echo no), app gone: $(running && echo no || echo yes)"
        else
            say "$V: CRASHED in the world"
        fi
    else
        say "$V: FAILED, not in the world (app running: $(running && echo yes || echo no))"
        $ADB exec-out screencap -p > "$D/failed.png" < /dev/null
    fi
    sh_ cat $GAME/logs/latest.log > "$D/latest.log"
    sh_ cat $FILES/latestlog.txt > "$D/launcher.log"
    $ADB logcat -d < /dev/null | grep -E "$APP|Unity|DEBUG|libc|Vivecraft|TestLaunch|AndroidRuntime" > "$D/logcat.log"
    grep -hE "SIG[A-Z]+|Game crashed|TestLaunch: FAILED|Fatal signal" "$D/logcat.log" "$D/launcher.log" | head -5 | tee -a "$OUT/summary.txt"
    say "$V: battery $(sh_ dumpsys battery | grep level: | tr -dc 0-9)%"
    if locked; then say "The headset has locked itself, stopping"; break; fi
done
