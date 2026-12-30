#!/bin/bash
# imports <exe>s twice, three at a time: with the PDB (truth) and without, with Function ID: import.sh <exe>...
f=(); for e in "$@"; do f+=("$(cygpath -aw "$e")"); done; set -- "${f[@]}"
cd "$(dirname "$0")"; run() { powershell -NoProfile -ExecutionPolicy Bypass -File run.ps1 "$@" | grep -E 'attached|SCRIPT ERROR|done'; }
for e in "$@"; do t=$(basename "$(cygpath "$e")" .exe); for k in -Truth ""; do
	while [ $(jobs -rp | wc -l) -ge 3 ]; do wait -n; done
	run -Tag $t -Exe "$e" $k &
done; done; wait
