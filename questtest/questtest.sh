#!/bin/bash
# Starts versions of the test app on a Quest over adb, without anyone in the headset, and collects what happened.
#
#   ./questtest.sh 26.2 26.4.1        (26.2 26.4.1 26.3 26.1.2 1.21.11 by default)
#
# 1.20.1 and newer open a world. 1.19.2 and 1.19.4 can't be told to do that, so they only go to the title screen.
#
# The headset has to be unlocked. The script never unlocks it, uninstalls anything or clears data.
# If MASK is a command, all logs go through it before they are written.
# It adds one world, "QuestTest", to each version, and leaves the other worlds alone.
# It stops when the app is already open, and below 25% battery (MIN_BATTERY),
# and when the headset gets too hot. Start it again to go on.
# The logs can hold account details once someone has signed in, so look at them before you share them.
# Results: results-<date>/<version>/ next to this script, and a summary in results-<date>/summary.txt

ADB=${ADB:-adb}
APP=com.qcxr.qcxr.mojotest
FILES=/sdcard/Android/data/$APP/files
HERE=$(cd "$(dirname "$0")" && pwd)
STAMP=$(date +%H%M%S)
OUT=$HERE/results-$STAMP
PLAY_SECONDS=${PLAY_SECONDS:-120}
MIN_BATTERY=${MIN_BATTERY:-25}
MASK=${MASK:-cat}
VERSIONS="$*"
[ -n "$VERSIONS" ] || VERSIONS="26.2 26.4.1 26.3 26.1.2 1.21.11"
mkdir -p "$OUT"

say() { echo "$(date +%H:%M:%S) $*" | tee -a "$OUT/summary.txt"; }
# adb reads from stdin, which would swallow the rest of a loop
sh_() { $ADB shell "$@" < /dev/null; }
connected() { [ "$($ADB get-state 2>/dev/null < /dev/null)" = device ]; }
locked() { sh_ dumpsys window | grep -q "isKeyguardShowing=true"; }
battery() { sh_ dumpsys battery | grep "^  level:" | tr -dc 0-9; }
masked() { sh_ cat "$1" 2> /dev/null | $MASK; }
running() { [ -n "$(sh_ pidof $APP)" ]; }

temperature() { sh_ dumpsys battery | grep "^  temperature:" | tr -dc 0-9; }
throttled() { [ "$(sh_ dumpsys thermalservice | grep -m1 "Thermal Status" | tr -dc 0-9)" -ge 3 ] 2> /dev/null; }

# Waits with the app closed until the headset has cooled down. The display stays on, because the headset can lock itself
cool_down() {
    local waited=0
    [ "$(temperature)" -ge 390 ] 2> /dev/null || return 0
    say "The headset has $(temperature) tenths of a degree, waiting until it's below 380"
    sh_ am force-stop $APP
    while [ $waited -lt 1800 ]; do
        sleep 60
        waited=$((waited + 60))
        connected || return 1
        [ "$(temperature)" -lt 380 ] && return 0
    done
    [ "$(temperature)" -lt 390 ]
}

# What wait_for found
reason() {
    case $1 in
        1) echo "timeout" ;;
        2) echo "the game has crashed or closed" ;;
        3) echo "the battery is low" ;;
        4) echo "the connection is gone" ;;
        5) echo "the headset is too hot" ;;
    esac
}

finish() {
    [ -n "$RECORDER" ] && kill "$RECORDER" 2> /dev/null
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
        connected || return 4
        [ "$(battery)" -lt "$MIN_BATTERY" ] 2> /dev/null && return 3
        { [ "$(temperature)" -ge 450 ] 2> /dev/null || throttled; } && return 5
        # The app needs a moment to start
        if [ $waited -gt 30 ] && ! running; then return 2; fi
        # The launcher opens again after the game, so the app still runs then
        sh_ "grep -q 'The game exited with code' $FILES/latestlog.txt 2>/dev/null" && return 2
    done
    return 1
}

if ! connected; then say "No headset"; exit 1; fi
if running; then say "The test app is open. Close it first, someone may be playing."; exit 1; fi
if locked; then say "LOCKED. Unlock the headset first."; exit 1; fi
trap finish EXIT
sh_ am broadcast -a com.oculus.vrpowermanager.prox_close > /dev/null
sleep 3
if locked; then say "LOCKED after waking up. Unlock the headset first."; exit 1; fi

for V in $VERSIONS; do
    if ! connected; then say "The connection is gone, stopping before $V"; break; fi
    if [ "$(battery)" -lt "$MIN_BATTERY" ]; then say "Battery $(battery)%, stopping before $V"; break; fi
    if throttled || ! cool_down; then say "The headset is too hot, stopping before $V"; break; fi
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
        wait_for "$GAME/logs/latest.log" "Sound engine started|Game took" 1200
        RESULT=$?
        [ $RESULT = 0 ] || say "$V: FAILED while installing or in the first start, $(reason $RESULT)"
        [ $RESULT = 0 ] && sleep 20
        $ADB exec-out screencap -p > "$D/first-start.png" < /dev/null
        masked $GAME/logs/latest.log > "$D/first-start-latest.log"
        masked $FILES/latestlog.txt > "$D/first-start-launcher.log"
        sh_ am force-stop $APP
        sleep 2
        set_logs_aside "$V-first-start"
        [ $RESULT -ge 3 ] && break
        [ $RESULT = 0 ] || continue
    fi

    # The world, and no first-run screen that waits for a click. A newer world would be refused or damaged
    case $V in
        26.2|26.3|26.4.1) W=26 ;;
        *) W=$V ;;
    esac
    WORLD=QuestTest
    [ -f "$HERE/world-$W.tar.gz" ] || WORLD=
    if [ -n "$WORLD" ] && ! sh_ "[ -f $GAME/saves/QuestTest/level.dat ]"; then
        # adb push isn't allowed to make folders there, but the shell is
        $ADB push "$HERE/world-$W.tar.gz" /data/local/tmp/questtest-world.tar.gz > /dev/null < /dev/null
        sh_ "mkdir -p $GAME/saves && tar -xzf /data/local/tmp/questtest-world.tar.gz -C $GAME/saves; rm /data/local/tmp/questtest-world.tar.gz"
        sh_ "chmod -R a+rwX $GAME/saves/QuestTest"
        sh_ "[ -f $GAME/saves/QuestTest/level.dat ]" || { say "$V: FAILED, the test world couldn't be copied"; continue; }
    fi
    sh_ "cd $GAME && if grep -q onboardAccessibility:true options.txt; then sed 's/onboardAccessibility:true/onboardAccessibility:false/' options.txt > /data/local/tmp/options.txt && cat /data/local/tmp/options.txt > options.txt; fi"

    BEFORE=$(sh_ "stat -c %Y $GAME/saves/QuestTest/level.dat 2> /dev/null")
    T=$(date +%s)
    if [ -n "$WORLD" ]; then PLACE="in the world"; READY="logged in with entity id"; else PLACE="on the title screen"; READY="Sound engine started"; fi
    start "$V" $WORLD
    wait_for "$GAME/logs/latest.log" "$READY" 420
    RESULT=$?
    if [ $RESULT = 0 ]; then
        say "$V: $PLACE after $(($(date +%s) - T)) s"
        # Streamed, because the headset's buffer is too small for it
        $ADB logcat -T 1 -s VrApi < /dev/null > "$D/vrapi.log" &
        RECORDER=$!
        sleep "$PLAY_SECONDS"
        kill $RECORDER 2> /dev/null
        RECORDER=
        if running; then
            $ADB exec-out screencap -p > "$D/world.png" < /dev/null
            say "$V: $(grep -o 'FPS=[0-9]*/[0-9]*' "$D/vrapi.log" | sed 's/FPS=//' | awk -F/ \
                '{n++; s+=$1; if ($1 < $2 - 3) low++; if (min == "" || $1 + 0 < min) min = $1 + 0; max = $2}
                 END {if (n) printf "%.1f of %d FPS on average, lowest second %d, %d of %d seconds too slow", s / n, max, min, low, n; else print "no FPS lines from the headset"}')"

            # Close the app like the Quest menu does, and see if the world is saved
            TASK=$(sh_ am stack list | grep "$APP" | grep -o 'taskId=[0-9]*' | head -1 | cut -d= -f2)
            sh_ am stack remove "$TASK" > "$D/close.txt" 2>&1
            sleep 15
            if running; then
                # Some versions of Android want the task around it
                ROOT=$(sh_ am stack list | awk -v app="$APP" '/^RootTask id=/ {split($2, id, "=")} index($0, app) && id[2] {print id[2]; exit}')
                sh_ am stack remove "$ROOT" >> "$D/close.txt" 2>&1
                sleep 15
            fi
            masked $GAME/logs/latest.log > "$D/latest.log"
            AFTER=$(sh_ "stat -c %Y $GAME/saves/QuestTest/level.dat 2> /dev/null")
            say "$V: closed (task $TASK), saving finished: $(grep -cE 'All dimensions are saved|Stopping worker threads' "$D/latest.log"), world file written: $([ "$AFTER" != "$BEFORE" ] && echo yes || echo no), app gone: $(running && echo no || echo yes)"
        else
            say "$V: CRASHED $PLACE"
        fi
    else
        say "$V: FAILED, not $PLACE, $(reason $RESULT)"
        $ADB exec-out screencap -p > "$D/failed.png" < /dev/null
    fi
    masked $GAME/logs/latest.log > "$D/latest.log"
    masked $FILES/latestlog.txt > "$D/launcher.log"
    $ADB logcat -d < /dev/null | grep -E "$APP|Unity|DEBUG|libc|Vivecraft|TestLaunch|AndroidRuntime" | $MASK > "$D/logcat.log"
    say "$V: menu room moved to the player: $(grep -c 'moved the menu room to the player' "$D/latest.log") times, VR connected: $(grep -c 'OpenXR initialized & VR connected' "$D/latest.log"), session mod: $(sh_ "[ -f $GAME/mods/Vivecraft-Session.jar ] && echo yes || echo no")"
    grep -hE "VR session (suspended|continues)|OpenXR stopped, (closing|disabling)|Failed to initialize VR|errored: XR_ERROR" "$D/latest.log" | grep -v PATH_UNSUPPORTED | sed 's/^\[[0-9:]*\] //' | sort | uniq -c | head -8 | tee -a "$OUT/summary.txt"
    say "$V: voice chat codecs loaded: $(grep -h 'Redirecting library load' "$D/launcher.log" "$D/logcat.log" | grep -oE 'lib[a-z]+4j\.so$' | sort -u | tr '\n' ' ')"
    grep -hE "Failed to validate (Opus|RNNoise|Speex|LAME)|libm.so.6|Failed to load library flite|narrator can.t speak" "$D/latest.log" "$D/launcher.log" | sort -u | head -6 | tee -a "$OUT/summary.txt"
    grep -hE "SIG[A-Z]+|Game crashed|TestLaunch: FAILED|Fatal signal" "$D/logcat.log" "$D/launcher.log" | head -5 | tee -a "$OUT/summary.txt"
    say "$V: battery $(battery)%, $(temperature) tenths of a degree"
    if [ $RESULT -ge 3 ]; then say "Stopping, $(reason $RESULT)"; break; fi
    if locked; then say "The headset has locked itself, stopping"; break; fi
done
