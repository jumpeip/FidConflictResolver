#!/bin/bash
# runs the resolver on imported samples in parallel, then scores: resolve.sh [-v] <tag>...
cd "$(dirname "$0")"; V=; [ "$1" = -v ] && { V=-v; shift; }
for t in "$@"; do while [ $(jobs -rp | wc -l) -ge 4 ]; do wait -n; done; rm -f work/$t.fid/report.tsv; powershell -NoProfile -ExecutionPolicy Bypass -File run.ps1 -Tag $t -Post ResolveFidConflicts.java,apply:true,report:report.tsv,-postScript,FcTestTruth.java,out:after.tsv,-postScript,FcTestSig.java > work/$t.out 2>&1 & done; wait; grep -hE "clear winner|SIG |signatures:|ERROR|Exception" $(printf "work/%s.out " "$@")
cd work; PYTHONUTF8=1 python ../score.py $V "$@" | cut -c1-330
