// Test helper (-preScript): pdb:true|false  fidb:<file> (throwaway settings dir only)
//@category FunctionID
import java.io.File;
import ghidra.app.script.GhidraScript;
import ghidra.feature.fid.db.*;
public class FcTestSetup extends GhidraScript {
	@Override protected void run() throws Exception {
		for (String a : getScriptArgs()) {
			if (a.startsWith("pdb:")) for (String n : new String[] {"PDB Universal", "PDB MSDIA", "DWARF"})
				if (getCurrentAnalysisOptionsAndValues(currentProgram).containsKey(n)) setAnalysisOption(currentProgram, n, a.substring(4));
			if (a.startsWith("off:")) {     // analyzers that do not influence function names
				String n = a.substring(4).replace('_', ' ');
				if (getCurrentAnalysisOptionsAndValues(currentProgram).containsKey(n)) setAnalysisOption(currentProgram, n, "false");
				else println("no analyzer " + n);
			}
			if (a.startsWith("fidb:")) { FidFile f = FidFileManager.getInstance().addUserFidFile(new File(a.substring(5))); f.setActive(true); println("attached " + f); }
		}
	}
}
