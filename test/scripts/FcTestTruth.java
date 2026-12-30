// Test helper: writes every symbol at every function entry (address, source, primary, name) to a TSV.
//@category FunctionID
import java.io.*;
import ghidra.app.script.GhidraScript;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;
public class FcTestTruth extends GhidraScript {
	@Override protected void run() throws Exception {
		try (PrintWriter w = new PrintWriter(getScriptArgs()[0].substring(4), "UTF-8")) {
			for (Function f : currentProgram.getFunctionManager().getFunctions(true))
				for (Symbol s : currentProgram.getSymbolTable().getSymbols(f.getEntryPoint()))
					w.println(f.getEntryPoint() + "\t" + s.getSource() + "\t" + s.isPrimary() + "\t" + s.getName(true));
		}
	}
}
