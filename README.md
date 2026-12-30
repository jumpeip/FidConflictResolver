# FidConflictResolver

A Ghidra script that picks the right name for functions Function ID left as `FID_conflict:...`.
Tested with Ghidra 12.2.

When several library functions have identical code, Function ID keeps all their names and marks a
conflict. The databases also record **where** each library function was (object file and offset), which
Function ID does not use. Linkers keep the functions of an object file together and in order, so the
neighbours of a conflict usually tell which candidate it is: `_itoa`, `_itoa_s`, `_ltoa` and `_ltoa_s`
are easy to tell apart once you see them in a row. The library version that the rest of the program
matches counts too, and a settled conflict helps to settle the ones next to it.

## Use

1. Download `ResolveFidConflicts.java` from the
   [latest release](https://github.com/jumpeip/FidConflictResolver/releases/latest) into your script folder
   (`ghidra_scripts` in your home folder), or clone this repository and add its
   `ghidra_scripts` folder in the Script Manager (*Manage Script Directories*).
2. After auto-analysis, run `ResolveFidConflicts.java` with the same Function ID databases attached.
3. **Yes** renames the clear winners; **No** changes nothing and only lists the candidates.
4. The table shows every conflict. Click a row to go there, **Choose Name...** to pick a candidate.

| Status | Meaning |
|---|---|
| resolved | clear winner, renamed |
| likely | good evidence, but the name is a lambda. Its hash changes with the library version, so the right one is often not in the database |
| open | the evidence does not separate the candidates |
| chosen | you picked the name |

Renaming also replaces the signature and removes the labels of the other candidates, and adds the
reason to the plate comment and to a *Function ID Conflict Resolved* bookmark. Undo
reverts the whole run (press it again if Ghidra's own follow-up analysis added an *Auto Analysis* step).
Names set by you or by an importer (PDB, DWARF, symbols) are never touched.

Headless: `-postScript ResolveFidConflicts.java apply:true report:C:\out\conflicts.tsv`

| Argument | Default | |
|---|---|---|
| `apply:true\|false` | ask (headless: true) | rename, or only report |
| `report:<file.tsv>` | | every conflict with all candidates and scores |
| `lambdas:true\|false` | false | also rename the "likely" lambdas |
| `min:<n>` | 0.5 | evidence a winner needs |
| `margin:<n>` | 0.75 | lead over the runner-up; lower = more names, more mistakes |

## Results

Statically linked MSVC programs, compared with their PDBs:

| Programs | Conflicts | Renamed | Correct |
|---|---|---|---|
| 7 builds used to set the thresholds | 426 | 117 | 117 |
| `hold_x64_MTd`, not used for that | 208 | 40 | 40 |

Of the 477 left open, the true name was in the database for 360, and was the first suggestion for 259
of those. Earlier, looser thresholds (`margin` 0.5, lambdas included) renamed more, but about one in
ten was wrong.

A Delphi 7 program (`delphi.fidb`, no PDB): 24 of 25 conflicts renamed; the 22 that FLIRT signatures
also name all agree.

## Limits

* It can only choose among the names Function ID found. If the right function is not in the database,
  the best remaining candidate can look convincing.
* Programs linked with a function order file, LTCG or PGO lose the original order. Expect fewer results.
* Identical functions the linker folded into one (`/OPT:ICF`) have several correct names.
* Rust: Function ID reduces most Rust conflicts to `<>` names, not `FID_conflict:`. Use
  `RustFidFixNames.java` from [rust-fid](https://github.com/jumpeip/rust-fid) for those.

## Tests

Set `GHIDRA_INSTALL_DIR`. `test/build.ps1` builds the `hold_*` samples (MSVC Build Tools),
`test/import.sh <exe>...` analyses them with and without PDB in a throwaway profile,
`test/resolve.sh <tag>...` runs the script and scores it against the PDB names. The other four builds
in the table are `types.c` and `classes.cpp` (x64 and x86) from
[UndefinedTypeFixer](https://github.com/jumpeip/UndefinedTypeFixer/tree/main/test/src).

## License

Apache License 2.0, see [LICENSE](LICENSE).
