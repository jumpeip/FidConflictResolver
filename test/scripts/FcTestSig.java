// Test helper (after the resolver): compares the parameters of each renamed function with its mangled name.
//@category FunctionID
import ghidra.app.script.GhidraScript;
import ghidra.app.util.demangler.*;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
public class FcTestSig extends GhidraScript {
	static String kinds(CharSequence s) {
		String t = s.toString().replace('_', ' ');
		return (t.contains("wchar t") ? "w" : "") + (t.contains("unsigned short") || t.contains("ushort") ? "u" : "") + (t.replace("char traits", "").matches(".*(^|[^w])char\\b.*") ? "c" : "");
	}

	@Override protected void run() throws Exception {
		int same = 0, plain = 0, bad = 0;
		var it = currentProgram.getBookmarkManager().getBookmarksIterator(BookmarkType.ANALYSIS);
		while (it.hasNext()) {
			Bookmark b = it.next();
			if (!b.getCategory().equals("Function ID Conflict Resolved")) continue;
			Function f = getFunctionAt(b.getAddress());
			DemangledFunction d = null;
			for (Symbol s : currentProgram.getSymbolTable().getSymbols(b.getAddress())) {
				DemangledObject o = DemanglerUtil.demangle(s.getName());
				if (o instanceof DemangledFunction x) d = x;
			}
			if (d == null) { plain++; continue; }
			int want = (int) d.getParameters().stream().filter(p -> !p.getType().getSignature().equals("void")).count();
			int have = (int) java.util.Arrays.stream(f.getParameters()).filter(p -> !p.isAutoParameter()).count();
			// the character type is what identical functions differ in most
			StringBuilder w = new StringBuilder(d.getReturnType() == null ? "" : d.getReturnType().getSignature()), h = new StringBuilder(f.getReturnType().getName());
			d.getParameters().forEach(p -> w.append(' ').append(p.getType().getSignature()));
			for (Parameter p : f.getParameters()) if (!p.isAutoParameter()) h.append(' ').append(p.getDataType().getName());
			if (want == have && kinds(w) .equals(kinds(h))) same++;
			else { bad++; println("SIG " + b.getAddress() + " want " + d.getSignature(false) + " have " + f.getPrototypeString(true, true) + " " + f.getSignatureSource()); }
		}
		println("signatures: " + same + " match the name, " + bad + " differ, " + plain + " plain C names");
	}
}
