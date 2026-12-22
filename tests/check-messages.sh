#!/bin/sh
# Run from the project root. Only the JSON tests require a disposable emulator.
set -eu
src=app/src/main/java/io/wotori/family
dir=$(mktemp -d)
trap 'rm -f "$dir"/classes/io/wotori/family/*.class "$dir"/dex/classes.dex
      rmdir "$dir"/classes/io/wotori/family "$dir"/classes/io/wotori "$dir"/classes/io "$dir"/classes "$dir"/dex "$dir"' EXIT
mkdir -p "$dir/classes" "$dir/dex"
javac -d "$dir/classes" "$src/MessageRoute.java" tests/MessageRouteTest.java "$src/ChatEntry.java" tests/ChatEntryTest.java
java -ea -cp "$dir/classes" io.wotori.family.MessageRouteTest
java -ea -cp "$dir/classes" io.wotori.family.ChatEntryTest
if [ "$#" -eq 0 ]; then exit 0; fi
case "$1" in emulator-[0-9]*) ;; *) echo 'Use a disposable emulator' >&2; exit 1;; esac
adb="$ANDROID_HOME/platform-tools/adb"
sdk="$ANDROID_HOME/platforms/android-36/android.jar"
javac -cp "$sdk:$dir/classes" -d "$dir/classes" "$src/BotPolicy.java" tests/BotPolicyTest.java
"$ANDROID_HOME/build-tools/36.0.0/d8" --min-api 29 --lib "$sdk" --output "$dir/dex" "$dir"/classes/io/wotori/family/*.class
remote=$("$adb" -s "$1" shell mktemp -d /data/local/tmp/family-test.XXXXXX | tr -d '\r')
case "$remote" in /data/local/tmp/family-test.??????) ;; *) exit 1;; esac
"$adb" -s "$1" push "$dir/dex/classes.dex" "$remote/"
"$adb" -s "$1" shell "chmod 444 '$remote/classes.dex' && CLASSPATH='$remote/classes.dex' app_process /system/bin io.wotori.family.BotPolicyTest"
"$adb" -s "$1" shell "rm '$remote/classes.dex' && rmdir '$remote'"
