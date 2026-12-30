// Resolves Function ID conflicts ("FID_conflict:..." names) after auto-analysis.
//
// When several library functions have the same code, Function ID keeps all of their names and marks
// the function as a conflict. The databases also store where each library function was located (object
// file and offset), which Function ID does not use. Linkers keep the functions of an object file
// together and in order, so the functions around a conflict usually tell which candidate it is.
// The library version that the rest of the program matches counts as well.
//
// Clear winners are renamed (Undo reverts the whole run); the others keep their FID_conflict name
// and are listed for review, best candidate first. Names set by a user or an importer are not touched.
//
// Script arguments (all optional; without a GUI the script applies the clear winners):
//   apply:true|false     rename clear winners, or only report
//   report:<file.tsv>    write every conflict with its candidates and scores
//   min:<n> margin:<n>   evidence a winner needs, and its lead over the runner-up
//   lambdas:true|false   also rename lambdas (their names depend on the library version; default false)
//@category FunctionID
//@menupath Tools.Function ID.Resolve FID Conflicts

import java.io.PrintWriter;
import java.util.*;

import ghidra.app.script.GhidraScript;
import ghidra.app.tablechooser.*;
import ghidra.app.util.demangler.*;
import ghidra.feature.fid.db.*;
import ghidra.feature.fid.service.*;
import ghidra.framework.options.Options;
import ghidra.program.model.address.Address;
import ghidra.program.model.data.DataType;
import ghidra.program.model.listing.*;
import ghidra.program.model.symbol.*;

public class ResolveFidConflicts extends GhidraScript {
	static final String CONFLICT = "FID_conflict:";
	static final String CONFLICT_BOOKMARK = "Function ID Conflict";
	static final String RESOLVED_BOOKMARK = "Function ID Conflict Resolved";
	static final String NOTE = "FID conflict resolved: ";

	/** Neighbours further apart than this in the library are not evidence. */
	static final long MAX_LIBRARY_GAP = 0x10000;
	/** How many matched functions to look back for a neighbour from the same object file. */
	static final int LOOK_BACK = 24;
	/** More places than this in one object file say nothing about where a function belongs. */
	static final int MAX_PLACES = 200;
	/** How much the neighbour of a neighbour counts. */
	static final double DECAY = 0.7;

	/** Fewer single matches than this do not show which library version was linked. */
	static final int MIN_FOR_LIBRARY = 20;

	/** A runner-up with more than this part of the winner's score makes it a close call. */
	static final double MAX_RUNNER_UP = 0.75;

	double min = 0.5, margin = 0.75;
	boolean lambdas = false;

	/** One library function that matches a function of the program. */
	static class Place {
		final Match match;
		final long offset;
		final String key, library;
		double before, after;

		Place(Match match, long offset, String key, String library) {
			this.match = match;
			this.offset = offset;
			this.key = key;
			this.library = library;
		}
	}

	/** A function of the program with everything Function ID finds for it. */
	static class Match {
		final Function function;
		final int index;
		final Map<String, String> names = new TreeMap<>();     // key -> name as in the database
		final Map<String, List<Place>> places = new HashMap<>(); // object file -> places
		final Set<String> libraries = new HashSet<>();
		String settled;                                        // key of the winner, once there is one

		Match(Function function, int index) {
			this.function = function;
			this.index = index;
		}

		/** A neighbour that could itself be many things is weak evidence. */
		double weight() {
			return settled != null ? 1 : 1.0 / names.size();
		}

		boolean possible(Place p) {
			return settled == null || settled.equals(p.key);
		}
	}

	static class Candidate {
		String name, shown;
		double score;
	}

	static class Conflict implements AddressableRowObject {
		Function function;
		List<Candidate> candidates = new ArrayList<>();
		String status = "open";

		@Override
		public Address getAddress() {
			return function.getEntryPoint();
		}

		Candidate best() {
			return candidates.get(0);
		}

		double lead() {
			return candidates.size() < 2 ? best().score : best().score - candidates.get(1).score;
		}
	}

	@Override
	protected void run() throws Exception {
		if (currentProgram == null) {
			printerr("Open a program first");
			return;
		}
		Boolean apply = null;
		String report = null;
		for (String a : getScriptArgs()) {
			String v = a.substring(a.indexOf(':') + 1);
			if (a.startsWith("apply:")) apply = Boolean.valueOf(v);
			else if (a.startsWith("report:")) report = v;
			else if (a.startsWith("lambdas:")) lambdas = Boolean.parseBoolean(v);
			else if (a.startsWith("min:")) min = Double.parseDouble(v);
			else if (a.startsWith("margin:")) margin = Double.parseDouble(v);
			else throw new IllegalArgumentException("Unknown argument: " + a);
		}

		List<Function> open = conflictFunctions();
		if (open.isEmpty()) {
			tell("There are no " + CONFLICT + " functions in this program.");
			return;
		}
		if (apply == null) {
			apply = isRunningHeadless() || askYesNo("Resolve FID conflicts",
				open.size() + " conflicts found.\n\nRename the clear winners now?\n" +
					"(No = change nothing, only list the candidates)");
		}

		Map<Address, Match> matches = search();
		if (matches == null) return;
		Map<String, Double> libraries = libraryShares(matches.values());

		// A settled conflict is evidence for the conflicts next to it, so repeat until nothing changes.
		Map<Address, Conflict> judged = new HashMap<>();
		for (boolean changed = true; changed;) {
			changed = false;
			link(matches.values());
			for (Function f : open) {
				Match m = matches.get(f.getEntryPoint());
				if (m == null || m.settled != null) continue;
				Conflict c = judge(m, libraries);
				judged.put(f.getEntryPoint(), c);
				if (clear(c)) {
					m.settled = key(c.best().name);
					changed = true;
				}
			}
		}

		List<Conflict> conflicts = new ArrayList<>();
		int missing = 0, resolved = 0;
		for (Function f : open) {
			Conflict c = judged.get(f.getEntryPoint());
			if (c == null) {
				missing++;
				continue;
			}
			if (clear(c)) {
				c.status = "clear";
				if (apply) {
					c.status = rename(c, c.best()) ? "resolved" : "rename failed";
					if (c.status.equals("resolved")) resolved++;
				}
			}
			else if (strong(c)) c.status = "likely";
			conflicts.add(c);
		}
		if (report != null) write(report, conflicts);

		long likely = conflicts.stream().filter(c -> c.status.equals("likely")).count();
		long clear = conflicts.stream().filter(c -> !c.status.equals("open")).count() - likely;
		String sum = open.size() + " conflicts, " + clear + " with a clear winner, " + resolved +
			" renamed, " + (open.size() - clear) + " left for review";
		if (likely > 0) sum += " (" + likely + " of them likely: lambdas, whose names depend on the library version)";
		if (missing > 0) {
			sum += "\n" + missing + " of them have no match in the active Function ID databases " +
				"(is the database that named them still attached?)";
		}
		tell(sum);
		if (!isRunningHeadless() && !conflicts.isEmpty()) show(conflicts);
	}

	private void tell(String s) {
		println(s);
		if (!isRunningHeadless()) popup(s);
	}

	private List<Function> conflictFunctions() {
		List<Function> out = new ArrayList<>();
		for (Function f : currentProgram.getFunctionManager().getFunctions(true)) {
			if (f.getName().startsWith(CONFLICT) &&
				f.getSymbol().getSource() == SourceType.ANALYSIS) out.add(f);
		}
		return out;
	}

	/** Runs the Function ID search again, with the settings of the Function ID analyzer. */
	private Map<Address, Match> search() throws Exception {
		FidService service = new FidService();
		Options o = currentProgram.getOptions(Program.ANALYSIS_PROPERTIES);
		float threshold = o.getFloat("Function ID.Instruction Count Threshold",
			service.getDefaultScoreThreshold());
		FidProgramID id = new FidProgramID(currentProgram,
			o.getBoolean("Function ID.Ignore Database Filters", false));
		if (!service.canProcess(id)) {
			tell("No active Function ID database fits this program.");
			return null;
		}
		monitor.setMessage("Searching Function ID databases");
		Map<Address, Match> out = new TreeMap<>();
		try (FidQueryService query = service.openFidQueryService(id, false)) {
			List<FidSearchResult> results =
				service.processProgram(currentProgram, query, threshold, monitor);
			if (results == null) return null;
			results.sort(Comparator.comparing(r -> r.function.getEntryPoint()));
			for (FidSearchResult r : results) {
				monitor.checkCancelled();
				if (r.matches.isEmpty() || r.function.isThunk()) continue;
				Match m = new Match(r.function, out.size());
				for (FidMatch fm : r.matches) {
					FunctionRecord rec = fm.getFunctionRecord();
					if (rec.getName() == null) continue;
					String key = key(rec.getName());
					m.names.putIfAbsent(key, rec.getName());
					// the same path can occur in several databases and library variants
					String file = rec.getFidDb().getName() + "|" + rec.getLibraryID() + "|" + rec.getDomainPath();
					String library = fm.getLibraryRecord().toString();
					m.libraries.add(library);
					m.places.computeIfAbsent(file, k -> new ArrayList<>())
							.add(new Place(m, rec.getEntryPoint(), key, library));
				}
				if (!m.names.isEmpty()) out.put(r.function.getEntryPoint(), m);
			}
		}
		return out;
	}

	/** Function ID treats names that differ only in leading underscores as the same. */
	static String key(String name) {
		return name.replaceFirst("^_+(?=.)", "");
	}

	/**
	 * Scores every place by the best chain of neighbours before and after it that lie in the same
	 * object file, in the same order and at a plausible distance.
	 */
	private void link(Collection<Match> all) throws Exception {
		Map<String, List<Match>> files = new HashMap<>();
		for (Match m : all) {
			for (Map.Entry<String, List<Place>> e : m.places.entrySet()) {
				if (e.getValue().size() <= MAX_PLACES) {
					files.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(m);
				}
			}
		}
		for (Match m : all) {
			for (List<Place> ps : m.places.values()) {
				for (Place p : ps) p.before = p.after = 0;
			}
		}
		monitor.setMessage("Comparing the order of functions");
		monitor.initialize(files.size());
		for (Map.Entry<String, List<Match>> e : files.entrySet()) {
			monitor.increment();
			List<Match> list = e.getValue();
			String file = e.getKey();
			for (int i = 1; i < list.size(); i++) {
				for (int j = i - 1; j >= 0 && list.get(i).index - list.get(j).index <= LOOK_BACK; j--) {
					for (Place b : list.get(i).places.get(file)) {
						for (Place a : list.get(j).places.get(file)) {
							double q = fit(a, b);
							if (q > 0) b.before = Math.max(b.before, q * (a.match.weight() + DECAY * a.before));
						}
					}
				}
			}
			for (int i = list.size() - 2; i >= 0; i--) {
				for (int j = i + 1; j < list.size() && list.get(j).index - list.get(i).index <= LOOK_BACK; j++) {
					for (Place a : list.get(i).places.get(file)) {
						for (Place b : list.get(j).places.get(file)) {
							double q = fit(a, b);
							if (q > 0) a.after = Math.max(a.after, q * (b.match.weight() + DECAY * b.after));
						}
					}
				}
			}
		}
	}

	/** 0 = a and b cannot be these two functions of one object file, 1 = the distance is right too. */
	static double fit(Place a, Place b) {
		if (!a.match.possible(a) || !b.match.possible(b)) return 0;
		long lib = b.offset - a.offset;
		if (lib <= 0 || lib > MAX_LIBRARY_GAP) return 0;
		long prog = b.match.function.getEntryPoint().subtract(a.match.function.getEntryPoint());
		if (prog > lib + lib / 4 + 64) return 0;       // a linker leaves functions out, it adds none
		return Math.abs(lib - prog) <= 32 + prog / 10 ? 1 : 0.6;
	}

	/** How many of the functions with a single name each library version explains (0..1). */
	private static Map<String, Double> libraryShares(Collection<Match> all) {
		Map<String, Double> out = new HashMap<>();
		long single = all.stream().filter(m -> m.names.size() == 1).count();
		if (single < MIN_FOR_LIBRARY) return out;
		for (Match m : all) {
			if (m.names.size() == 1) for (String l : m.libraries) out.merge(l, 1.0 / single, Double::sum);
		}
		return out;
	}

	private Conflict judge(Match m, Map<String, Double> libraries) {
		Conflict c = new Conflict();
		c.function = m.function;
		Map<String, Double> scores = new HashMap<>();
		for (List<Place> ps : m.places.values()) {
			for (Place p : ps) {
				scores.merge(p.key, p.before + p.after + libraries.getOrDefault(p.library, 0.0), Math::max);
			}
		}
		for (Map.Entry<String, String> e : m.names.entrySet()) {
			Candidate k = new Candidate();
			k.name = e.getValue();
			k.score = scores.getOrDefault(e.getKey(), 0.0);
			k.shown = demangled(k.name);
			c.candidates.add(k);
		}
		c.candidates.sort(Comparator.comparingDouble((Candidate k) -> -k.score).thenComparing(k -> k.name));
		return c;
	}

	/** The evidence for the best candidate is good and the runner-up is well behind. */
	private boolean strong(Conflict c) {
		double best = c.best().score;
		return best >= min && c.lead() >= margin && best - c.lead() <= MAX_RUNNER_UP * best;
	}

	/**
	 * Lambda names contain a hash that changes with the library version, so the right one is often not in
	 * the database, and a neighbour in the same file looks just as good. They are only suggested.
	 */
	private boolean clear(Conflict c) {
		return strong(c) && (lambdas || !c.best().name.contains("lambda_"));
	}

	private String demangled(String name) {
		DemangledObject d = NameVersions.demangle(currentProgram, name);
		return d == null ? name : d.getOriginalDemangled() != null && !d.getOriginalDemangled().equals(name)
				? d.getOriginalDemangled() : d.getSignature(false);
	}

	/** Gives the function the candidate's name and removes what Function ID left of the others. */
	private boolean rename(Conflict c, Candidate k) {
		Function f = c.function;
		Address at = f.getEntryPoint();
		if (f.getSymbol().getSource() != SourceType.ANALYSIS) return false;
		try {
			// the candidates are labels at the entry, also the winner: remove them before renaming
			for (Symbol s : currentProgram.getSymbolTable().getSymbols(at)) {
				if (!s.isPrimary() && s.getSource() == SourceType.ANALYSIS) s.delete();
			}
			f.setParentNamespace(currentProgram.getGlobalNamespace());
			f.setName(k.name, SourceType.ANALYSIS);
			dropSignature(c);
			DemangledObject d = NameVersions.demangle(currentProgram, k.name);
			if (d != null) d.applyTo(currentProgram, at, new DemanglerOptions(), monitor);
		}
		catch (Exception e) {
			printerr("Cannot rename " + at + " to " + k.name + ": " + e.getMessage());
			return false;
		}
		BookmarkManager bm = currentProgram.getBookmarkManager();
		Bookmark b = bm.getBookmark(at, BookmarkType.ANALYSIS, CONFLICT_BOOKMARK);
		if (b != null) bm.removeBookmark(b);
		String why = String.format(Locale.ROOT, "%s (score %.2f, next %.2f)", k.shown, k.score,
			c.candidates.stream().filter(x -> x != k).mapToDouble(x -> x.score).max().orElse(0));
		bm.setBookmark(at, BookmarkType.ANALYSIS, RESOLVED_BOOKMARK, why);
		String old = f.getComment();
		f.setComment((old == null || old.isEmpty() ? "" : old + "\n\n") + NOTE + why);
		return true;
	}

	/**
	 * The demangler gave the function the signature of one of the candidates, and it does not replace a
	 * signature that is already there. Without this the winner would keep the signature of a loser.
	 */
	private void dropSignature(Conflict c) throws Exception {
		Function f = c.function;
		// the Microsoft demangler marks its signatures as imported
		if (f.getSignatureSource() == SourceType.USER_DEFINED) return;
		if (c.candidates.stream().noneMatch(x -> NameVersions.demangle(currentProgram, x.name) != null)) return;
		f.setCustomVariableStorage(false);
		f.updateFunction(Function.UNKNOWN_CALLING_CONVENTION_STRING,
			new ReturnParameterImpl(DataType.DEFAULT, currentProgram), List.of(),
			Function.FunctionUpdateType.DYNAMIC_STORAGE_FORMAL_PARAMS, true, SourceType.DEFAULT);
		f.setSignatureSource(SourceType.DEFAULT);
	}

	private void write(String file, List<Conflict> conflicts) throws Exception {
		try (PrintWriter w = new PrintWriter(file, "UTF-8")) {
			w.println("address\tstatus\tscore\tlead\tcandidate\tdemangled");
			for (Conflict c : conflicts) {
				for (Candidate k : c.candidates) {
					w.printf(Locale.ROOT, "%s\t%s\t%.3f\t%.3f\t%s\t%s%n", c.getAddress(), c.status, k.score,
						c.lead(), k.name, k.shown);
				}
			}
		}
		println("Report: " + file);
	}

	/** Table for review: the button asks for the name of the selected function. */
	private void show(List<Conflict> conflicts) {
		TableChooserExecutor pick = new TableChooserExecutor() {
			@Override
			public String getButtonName() {
				return "Choose Name...";
			}

			@Override
			public boolean execute(AddressableRowObject row) {
				Conflict c = (Conflict) row;
				List<String> items = new ArrayList<>();
				for (Candidate k : c.candidates) {
					items.add(String.format(Locale.ROOT, "%.2f  %s", k.score, k.shown));
				}
				try {
					String s = askChoice("Name for " + c.getAddress(), "Candidate (evidence, name)", items, items.get(0));
					if (rename(c, c.candidates.get(items.indexOf(s)))) c.status = "chosen";
				}
				catch (Exception e) {
					// cancelled: leave it as it is
				}
				return false; // keep the row
			}
		};
		TableChooserDialog d = createTableChooserDialog("FID conflicts", pick);
		d.addCustomColumn(column("Status", c -> c.status));
		d.addCustomColumn(column("Name", c -> c.function.getName(true)));
		d.addCustomColumn(column("Best candidate", c -> c.best().shown));
		d.addCustomColumn(column("Score", c -> String.format(Locale.ROOT, "%.2f", c.best().score)));
		d.addCustomColumn(column("Lead", c -> String.format(Locale.ROOT, "%.2f", c.lead())));
		d.addCustomColumn(column("Candidates", c -> String.valueOf(c.candidates.size())));
		for (Conflict c : conflicts) d.add(c);
		d.show();
	}

	private static StringColumnDisplay column(String title, java.util.function.Function<Conflict, String> value) {
		return new StringColumnDisplay() {
			@Override
			public String getColumnName() {
				return title;
			}

			@Override
			public String getColumnValue(AddressableRowObject row) {
				return value.apply((Conflict) row);
			}
		};
	}
}
