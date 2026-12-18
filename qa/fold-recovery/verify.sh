#!/usr/bin/env bash
set -euo pipefail
# Provide a local Java 17 home and the Forge development classpath (newline-separated). No downloads.
test "$#" -eq 3 || { echo "usage: verify.sh JAVA17_HOME FORGE_CLASSPATH_FILE OUTPUT_DIR" >&2; exit 2; }
jdk=$(realpath "$1")
forge=$(realpath "$2")
out=$(realpath -m "$3")
cd "$(dirname "$0")/../.."
mkdir -p "$out"/classes
readarray -t sources < <(find src/main/java -name '*.java' ! -path '*/compat/jei/*' | sort)
classpath=$(paste -sd: "$forge")
"$jdk/bin/javac" -J-Xmx300m --release 17 -encoding UTF-8 -proc:none -cp "$classpath" -d "$out/classes" "${sources[@]}" qa/fold-recovery/*Check.java
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldEnergyCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldCellAccountsCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldFuelGraphCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldGeneratorBudgetCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldProfilePricingCheck
"$jdk/bin/java" -Xmx80m -Djava.io.tmpdir="$out" -cp "$out/classes:$classpath" dev.voidaperture.FoldProfileStoreCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldWhiteWorkCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.FoldOrbitWorkCheck
"$jdk/bin/java" -Xmx64m -cp "$out/classes" dev.voidaperture.projection.ConditionerRecoveryCheck
python3 - <<'PY'
from pathlib import Path
import json
entries=list(Path('src/main/resources').rglob('*.json'))
for p in entries:
    with p.open() as f: json.load(f)
print(f'Parsed {len(entries)} resource JSON files')
PY
