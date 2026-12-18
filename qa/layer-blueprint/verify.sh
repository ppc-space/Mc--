#!/usr/bin/env bash
set -euo pipefail
if [ "$#" -ne 3 ]; then
    printf 'usage: bash verify.sh /path/to/jdk17 /path/to/classpath-lines.txt /path/to/disposable-output\n' >&2
    exit 2
fi
jdk=$(realpath "$1")
cps=$(realpath "$2")
out=$(realpath -m "$3")
cd "$(dirname "$0")/../.."
mkdir -p "$out/classes"
cp=$(paste -sd: "$cps")
mapfile -t java_src < <(find src/main/java -type f -name '*.java' -print | sort)
"$jdk/bin/javac" -J-Xmx250m -J-XX:ActiveProcessorCount=1 -proc:none --release 17 -encoding UTF-8 \
   -cp "$cp" -d "$out/classes" "${java_src[@]}" qa/layer-blueprint/LayerBlueprintChecks.java
"$jdk/bin/java" -Xmx70m -XX:ActiveProcessorCount=1 -cp "$out/classes:src/main/resources:$cp" dev.voidaperture.LayerBlueprintChecks
