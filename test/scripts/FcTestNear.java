// Test helper: lists the matched functions around an address with the places of a given object file name.
//@category FunctionID
import java.util.*;
import ghidra.app.script.GhidraScript;
import ghidra.feature.fid.db.*;
import ghidra.feature.fid.service.*;
public class FcTestNear extends GhidraScript {
	@Override protected void run() throws Exception {
		FidService s = new FidService();
		try (FidQueryService q = s.openFidQueryService(new FidProgramID(currentProgram, false), false)) {
			List<FidSearchResult> l = s.processProgram(currentProgram, q, s.getDefaultScoreThreshold(), monitor);
			l.sort(Comparator.comparing(r -> r.function.getEntryPoint()));
			for (String a : getScriptArgs()) for (int i = 0; i < l.size(); i++) if (l.get(i).function.getEntryPoint().equals(toAddr(a)))
				for (int j = Math.max(0, i - 4); j < Math.min(l.size(), i + 5); j++) {
					TreeSet<String> t = new TreeSet<>();
					for (FidMatch m : l.get(j).matches) { FunctionRecord f = m.getFunctionRecord(); String p = f.getDomainPath(); t.add(f.getName().substring(0, Math.min(50, f.getName().length())) + " " + m.getLibraryRecord() + " " + p.substring(p.lastIndexOf('/') + 1) + "+" + Long.toHexString(f.getEntryPoint())); }
					println((j == i ? "* " : "  ") + l.get(j).function.getEntryPoint() + " " + t.size() + " " + new ArrayList<>(t).subList(0, Math.min(7, t.size())));
				}
		}
	}
}
