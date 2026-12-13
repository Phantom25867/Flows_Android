import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * GoFlows i18n tool.
 *
 *  convert <kt> <registry.tsv> <skip.txt> <dry|apply> [from to]
 *      Turns user-facing string literals into txt(R.string.key, args...).
 *      registry.tsv: key \t format (shared between files, appended).
 *      skip.txt: lines "L123" (skip all literals on that line) or "L123:substring".
 *  xml <tsv> <out.xml> [baseRegistry]
 *      Builds an Android resources file. With baseRegistry, validates keys/placeholders.
 */
public class I18nTool {

    // ---------- literal model ----------
    static final class Part {
        final boolean template; // true -> expression
        final String text;      // decoded text (if !template)
        final int exprStart, exprEnd; // source range of expression (if template)
        final boolean simple;   // $ident form
        Part(String text) { this.template = false; this.text = text; exprStart = exprEnd = -1; simple = false; }
        Part(int s, int e, boolean simple) { this.template = true; this.text = null; exprStart = s; exprEnd = e; this.simple = simple; }
    }

    static final class Lit {
        int start, end; // [start, end) including quotes
        boolean raw;
        List<Part> parts = new ArrayList<>();
        String plainText() {
            StringBuilder sb = new StringBuilder();
            for (Part p : parts) if (!p.template) sb.append(p.text);
            return sb.toString();
        }
    }

    static String src;
    static int[] lineStarts;

    static int lineOf(int pos) {
        int lo = 0, hi = lineStarts.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (lineStarts[mid] <= pos) lo = mid; else hi = mid - 1;
        }
        return lo + 1;
    }

    // ---------- lexing ----------
    /** Parses a string literal starting at p (src[p]=='"'). */
    static Lit parseLiteral(int p) {
        Lit lit = new Lit();
        lit.start = p;
        if (src.startsWith("\"\"\"", p)) {
            lit.raw = true;
            int i = p + 3;
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (src.startsWith("\"\"\"", i)) {
                    int j = i + 3;
                    while (j < src.length() && src.charAt(j) == '"') j++;
                    lit.end = j;
                    lit.parts.add(new Part(sb.toString()));
                    return lit;
                }
                char c = src.charAt(i);
                if (c == '$' && i + 1 < src.length() && src.charAt(i + 1) == '{') {
                    int close = matchBrace(i + 1);
                    i = close + 1;
                    continue;
                }
                sb.append(c);
                i++;
            }
        }
        int i = p + 1;
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = src.charAt(i);
            if (c == '\n') throw new IllegalStateException("Unterminated string at line " + lineOf(p));
            if (c == '\\') {
                char n = src.charAt(i + 1);
                switch (n) {
                    case 'n': sb.append('\n'); i += 2; break;
                    case 't': sb.append('\t'); i += 2; break;
                    case 'r': sb.append('\r'); i += 2; break;
                    case 'b': sb.append('\b'); i += 2; break;
                    case '"': case '\'': case '\\': case '$': sb.append(n); i += 2; break;
                    case 'u': sb.append((char) Integer.parseInt(src.substring(i + 2, i + 6), 16)); i += 6; break;
                    default: throw new IllegalStateException("Bad escape at line " + lineOf(i));
                }
                continue;
            }
            if (c == '$' && i + 1 < src.length()) {
                char n = src.charAt(i + 1);
                if (n == '{') {
                    if (sb.length() > 0) { lit.parts.add(new Part(sb.toString())); sb.setLength(0); }
                    int close = matchBrace(i + 1);
                    lit.parts.add(new Part(i + 2, close, false));
                    i = close + 1;
                    continue;
                }
                if (Character.isLetter(n) || n == '_') {
                    if (sb.length() > 0) { lit.parts.add(new Part(sb.toString())); sb.setLength(0); }
                    int j = i + 1;
                    while (j < src.length() && (Character.isLetterOrDigit(src.charAt(j)) || src.charAt(j) == '_')) j++;
                    lit.parts.add(new Part(i + 1, j, true));
                    i = j;
                    continue;
                }
            }
            if (c == '"') {
                if (sb.length() > 0) lit.parts.add(new Part(sb.toString()));
                lit.end = i + 1;
                return lit;
            }
            sb.append(c);
            i++;
        }
    }

    /** Given position of '{', returns position of matching '}' (code-aware). */
    static int matchBrace(int open) {
        int depth = 0;
        int i = open;
        while (i < src.length()) {
            char c = src.charAt(i);
            if (c == '"') { i = parseLiteral(i).end; continue; }
            if (c == '\'') { i = skipChar(i); continue; }
            if (c == '/' && i + 1 < src.length() && src.charAt(i + 1) == '/') { i = src.indexOf('\n', i); if (i < 0) i = src.length(); continue; }
            if (c == '/' && i + 1 < src.length() && src.charAt(i + 1) == '*') { i = skipBlockComment(i); continue; }
            if (c == '{') depth++;
            else if (c == '}') { depth--; if (depth == 0) return i; }
            i++;
        }
        throw new IllegalStateException("Unbalanced brace from line " + lineOf(open));
    }

    static int skipChar(int i) {
        // 'x', escaped char, or unicode escape
        if (src.charAt(i + 1) == '\\') {
            if (src.charAt(i + 2) == 'u') return i + 8;
            return i + 4;
        }
        return i + 3;
    }

    static int skipBlockComment(int i) {
        int depth = 0;
        while (i < src.length()) {
            if (src.startsWith("/*", i)) { depth++; i += 2; continue; }
            if (src.startsWith("*/", i)) { depth--; i += 2; if (depth == 0) return i; continue; }
            i++;
        }
        return i;
    }

    // ---------- decisions ----------
    static final Pattern CALL_SKIP = Pattern.compile(
        "(?:\\b(?:getString|putString|getBoolean|putBoolean|getInt|putInt|getLong|putLong|getFloat|putFloat|getStringSet|putStringSet|" +
        "optString|optLong|optDouble|optInt|optBoolean|optJSONArray|optJSONObject|getJSONArray|getJSONObject|getDouble|has|put|remove|contains|containsKey|" +
        "stringPreferencesKey|booleanPreferencesKey|intPreferencesKey|longPreferencesKey|doublePreferencesKey|floatPreferencesKey|stringSetPreferencesKey|" +
        "getSharedPreferences|Regex|toRegex|SimpleDateFormat|ofPattern|startsWith|endsWith|split|replace|substringAfter|substringBefore|substringAfterLast|substringBeforeLast|" +
        "removePrefix|removeSuffix|equals|getIdentifier|putExtra|getStringExtra|parse|File|createTempFile|forLanguageTag|getSystemService|collection|document|whereEqualTo|" +
        "setAction|Intent|addCategory|getColumnIndex|d|e|w|i|v|wtf|format|indexOf|lastIndexOf|trimEnd|trimStart|NotificationChannel|uniqueWork|enqueueUniquePeriodicWork|enqueueUniqueWork|" +
        "OneTimeWorkRequestBuilder|PeriodicWorkRequestBuilder|addTag|setPackage|Locale|joinToString)\\s*\\((?:[^()\"]*,\\s*)?\\s*)$");
    static final Pattern CONST = Pattern.compile("const\\s+val\\s+\\w+\\s*(?::\\s*String)?\\s*=\\s*$");
    static final Pattern ANNOT = Pattern.compile("@[\\w.:]+\\s*\\(\\s*(?:\\w+\\s*=\\s*)?$");
    static final Pattern TURKISH = Pattern.compile("[çğıöşüÇĞİÖŞÜ]");
    static final Pattern LETTER = Pattern.compile("\\p{L}");

    static String decide(Lit lit) {
        if (lit.raw) return "RAW";
        String text = lit.plainText();
        if (!LETTER.matcher(text).find()) return null; // silent
        String before = src.substring(Math.max(0, lit.start - 160), lit.start);
        String beforeTrim = before.replaceAll("\\s+$", "");
        String after = src.substring(lit.end, Math.min(src.length(), lit.end + 20)).replaceAll("^\\s+", "");
        if (beforeTrim.endsWith("==") || beforeTrim.endsWith("!=") || after.startsWith("==") || after.startsWith("!=") || after.startsWith("->"))
            return "CMP";
        if (CONST.matcher(before).find()) return "CONST";
        if (ANNOT.matcher(before).find()) return "ANNOT";
        if (CALL_SKIP.matcher(before).find()) return "CALL";
        boolean hasSpace = text.contains(" ");
        boolean hasTemplates = lit.parts.stream().anyMatch(p -> p.template);
        if (!hasSpace && !hasTemplates) {
            if (text.matches(".*[_./:#\\\\].*")) return "ID";
            if (text.matches("[A-Z0-9]+")) return "ID";
            if (text.matches("[a-z0-9]+") ) return "ID";
            if (text.matches("[a-z]+[A-Z][A-Za-z0-9]*")) return "ID"; // camelCase
        }
        return "CONVERT";
    }

    // ---------- registry ----------
    static LinkedHashMap<String, String> regKeyToFmt = new LinkedHashMap<>();
    static HashMap<String, String> regFmtToKey = new HashMap<>();
    static final Set<String> RESERVED = new HashSet<>(Arrays.asList(
        "abstract", "as", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue", "default", "do",
        "double", "else", "enum", "extends", "false", "final", "finally", "float", "for", "fun", "goto", "if", "implements", "import", "in",
        "instanceof", "int", "interface", "is", "long", "native", "new", "null", "object", "package", "private", "protected", "public",
        "return", "short", "static", "strictfp", "super", "switch", "synchronized", "this", "throw", "throws", "transient", "true", "try",
        "typealias", "val", "var", "void", "volatile", "when", "while", "app_name"));

    static String translit(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case 'ç': case 'Ç': sb.append('c'); break;
                case 'ğ': case 'Ğ': sb.append('g'); break;
                case 'ı': case 'I': case 'İ': case 'i': sb.append('i'); break;
                case 'ö': case 'Ö': sb.append('o'); break;
                case 'ş': case 'Ş': sb.append('s'); break;
                case 'ü': case 'Ü': sb.append('u'); break;
                case 'â': case 'Â': sb.append('a'); break;
                default: sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    static String keyFor(String fmt) {
        String existing = regFmtToKey.get(fmt);
        if (existing != null) return existing;
        String base = translit(fmt.replaceAll("%\\d+\\$s", " ").replace("%%", " "));
        String[] words = base.split("[^a-z0-9]+");
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append('_');
            sb.append(w);
            if (++count == 4 || sb.length() >= 28) break;
        }
        String key = sb.length() == 0 ? "text" : sb.toString();
        if (key.length() > 32) key = key.substring(0, 32).replaceAll("_+$", "");
        if (Character.isDigit(key.charAt(0))) key = "n_" + key;
        if (RESERVED.contains(key) || key.startsWith("exp_") || key.startsWith("inc_")) key = key + "_txt";
        String unique = key;
        int n = 2;
        while (regKeyToFmt.containsKey(unique)) unique = key + "_" + (n++);
        regKeyToFmt.put(unique, fmt);
        regFmtToKey.put(fmt, unique);
        return unique;
    }

    static void loadRegistry(Path p) throws IOException {
        if (!Files.exists(p)) return;
        for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
            if (line.isEmpty()) continue;
            int tab = line.indexOf('\t');
            String key = line.substring(0, tab);
            String fmt = tsvDecode(line.substring(tab + 1));
            regKeyToFmt.put(key, fmt);
            regFmtToKey.putIfAbsent(fmt, key);
        }
    }

    static void saveRegistry(Path p) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : regKeyToFmt.entrySet()) sb.append(e.getKey()).append('\t').append(tsvEncode(e.getValue())).append('\n');
        Files.write(p, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    static String tsvEncode(String s) { return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t"); }
    static String tsvDecode(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                if (n == 'n') sb.append('\n'); else if (n == 't') sb.append('\t'); else sb.append(n);
            } else sb.append(c);
        }
        return sb.toString();
    }

    // ---------- rewrite ----------
    static Set<Integer> skipLines = new HashSet<>();
    static Map<Integer, List<String>> skipSubs = new HashMap<>();
    static int rangeFrom = 1, rangeTo = Integer.MAX_VALUE;
    static boolean dry;
    static StringBuilder report = new StringBuilder();
    static int converted;

    static boolean userSkipped(Lit lit) {
        int line = lineOf(lit.start);
        if (skipLines.contains(line)) return true;
        List<String> subs = skipSubs.get(line);
        if (subs != null) {
            String t = lit.plainText();
            for (String s : subs) if (t.contains(s)) return true;
        }
        return false;
    }

    static String rewrite(int from, int to) {
        StringBuilder out = new StringBuilder();
        int i = from;
        while (i < to) {
            char c = src.charAt(i);
            if (c == '/' && i + 1 < to && src.charAt(i + 1) == '/') {
                int e = src.indexOf('\n', i); if (e < 0 || e > to) e = to;
                out.append(src, i, e); i = e; continue;
            }
            if (c == '/' && i + 1 < to && src.charAt(i + 1) == '*') {
                int e = skipBlockComment(i);
                out.append(src, i, e); i = e; continue;
            }
            if (c == '\'') {
                int e = skipChar(i);
                out.append(src, i, e); i = e; continue;
            }
            if (c == '"') {
                Lit lit = parseLiteral(i);
                out.append(emit(lit));
                i = lit.end;
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    static String emit(Lit lit) {
        int line = lineOf(lit.start);
        boolean inRange = line >= rangeFrom && line <= rangeTo;
        String decision = inRange ? decide(lit) : null;
        if (decision != null && decision.equals("CONVERT") && userSkipped(lit)) decision = "USERSKIP";
        if (decision != null && inRange) {
            String ctx = src.substring(Math.max(0, lit.start - 28), lit.start).replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
            report.append('L').append(line).append('\t').append(decision).append('\t')
                  .append(tsvEncode(displayText(lit))).append("\t…").append(ctx.trim()).append('\n');
        }
        if (lit.raw) return src.substring(lit.start, lit.end);
        if ("CONVERT".equals(decision)) {
            StringBuilder fmt = new StringBuilder();
            List<String> args = new ArrayList<>();
            boolean hasArgs = lit.parts.stream().anyMatch(p -> p.template);
            for (Part p : lit.parts) {
                if (p.template) {
                    args.add(rewrite(p.exprStart, p.exprEnd).trim());
                    fmt.append('%').append(args.size()).append("$s");
                } else {
                    fmt.append(hasArgs ? p.text.replace("%", "%%") : p.text);
                }
            }
            String key = keyFor(fmt.toString());
            converted++;
            StringBuilder call = new StringBuilder("txt(R.string.").append(key);
            for (String a : args) call.append(", ").append(a);
            call.append(')');
            return call.toString();
        }
        // keep literal, but rewrite nested template expressions
        StringBuilder sb = new StringBuilder();
        int pos = lit.start;
        for (Part p : lit.parts) {
            if (p.template && !p.simple) {
                sb.append(src, pos, p.exprStart);
                sb.append(rewrite(p.exprStart, p.exprEnd));
                pos = p.exprEnd;
            }
        }
        sb.append(src, pos, lit.end);
        return sb.toString();
    }

    static String displayText(Lit lit) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Part p : lit.parts) {
            if (p.template) sb.append('{').append(src, p.exprStart, p.exprEnd).append('}');
            else sb.append(p.text);
        }
        return sb.toString();
    }

    static String ensureImports(String code) {
        String[] needed = {"import com.gokhan.goflows.R", "import com.gokhan.goflows.i18n.txt"};
        String pkg = "";
        Matcher m = Pattern.compile("(?m)^package\\s+([\\w.]+)").matcher(code);
        if (m.find()) pkg = m.group(1);
        StringBuilder add = new StringBuilder();
        for (String imp : needed) {
            if (imp.endsWith(".R") && pkg.equals("com.gokhan.goflows")) continue;
            if (!Pattern.compile("(?m)^" + Pattern.quote(imp) + "\\s*$").matcher(code).find()) add.append(imp).append('\n');
        }
        if (add.length() == 0) return code;
        Matcher last = Pattern.compile("(?m)^import .*$").matcher(code);
        int insertAt = -1;
        while (last.find()) insertAt = last.end();
        if (insertAt < 0) {
            m.reset();
            if (!m.find()) return add + code;
            insertAt = m.end();
            return code.substring(0, insertAt) + "\n\n" + add + code.substring(insertAt);
        }
        return code.substring(0, insertAt) + "\n" + add.toString().replaceAll("\n$", "") + code.substring(insertAt);
    }

    // ---------- xml ----------
    static String xmlValue(String s, boolean quoteWs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '\\': sb.append("\\\\"); break;
                case '\'': sb.append("\\'"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\t': sb.append("\\t"); break;
                case '@': sb.append(i == 0 ? "\\@" : "@"); break;
                case '?': sb.append(i == 0 ? "\\?" : "?"); break;
                default: sb.append(c);
            }
        }
        String v = sb.toString();
        if (quoteWs && (s.startsWith(" ") || s.endsWith(" ") || s.contains("  "))) v = "\"" + v + "\"";
        return v;
    }

    static final Pattern PH = Pattern.compile("%(\\d+)\\$[sd]");

    static List<String> placeholders(String s) {
        List<String> list = new ArrayList<>();
        Matcher m = PH.matcher(s);
        while (m.find()) list.add(m.group());
        Collections.sort(list);
        return list;
    }

    /** Returns problem description or null. */
    static String validateFormat(String s, boolean formatted) {
        if (!formatted) return null;
        // every % must be %% or %n$s / %n$d
        Matcher m = Pattern.compile("%").matcher(s);
        int i = 0;
        while ((i = s.indexOf('%', i)) >= 0) {
            if (s.startsWith("%%", i)) { i += 2; continue; }
            Matcher ph = Pattern.compile("^%\\d+\\$[sd]").matcher(s.substring(i));
            if (ph.find()) { i += ph.end(); continue; }
            return "stray % at " + i;
        }
        return null;
    }

    static void buildXml(Path tsv, Path out, Path base) throws IOException {
        LinkedHashMap<String, String> strings = new LinkedHashMap<>();
        LinkedHashMap<String, LinkedHashMap<String, String>> plurals = new LinkedHashMap<>();
        for (String line : Files.readAllLines(tsv, StandardCharsets.UTF_8)) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            int tab = line.indexOf('\t');
            if (tab < 0) throw new IllegalStateException("No tab: " + line);
            String key = line.substring(0, tab).trim();
            String val = tsvDecode(line.substring(tab + 1));
            int hash = key.indexOf('#');
            if (hash > 0) {
                plurals.computeIfAbsent(key.substring(0, hash), k -> new LinkedHashMap<>()).put(key.substring(hash + 1), val);
            } else {
                if (strings.put(key, val) != null) throw new IllegalStateException("Duplicate key " + key + " in " + tsv);
            }
        }
        List<String> problems = new ArrayList<>();
        if (base != null) {
            LinkedHashMap<String, String> bs = new LinkedHashMap<>();
            Set<String> bp = new HashSet<>();
            for (String line : Files.readAllLines(base, StandardCharsets.UTF_8)) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                int tab = line.indexOf('\t');
                String key = line.substring(0, tab).trim();
                int hash = key.indexOf('#');
                if (hash > 0) bp.add(key.substring(0, hash));
                else bs.put(key, tsvDecode(line.substring(tab + 1)));
            }
            for (String k : bs.keySet()) {
                if (!strings.containsKey(k)) problems.add("missing " + k);
                else if (!placeholders(bs.get(k)).equals(placeholders(strings.get(k))))
                    problems.add("placeholders differ " + k + ": " + placeholders(bs.get(k)) + " vs " + placeholders(strings.get(k)));
            }
            for (String k : strings.keySet()) if (!bs.containsKey(k)) problems.add("extra " + k);
            for (String k : bp) if (!plurals.containsKey(k)) problems.add("missing plural " + k);
            for (String k : plurals.keySet()) if (!bp.contains(k)) problems.add("extra plural " + k);
            for (String k : plurals.keySet()) if (!plurals.get(k).containsKey("other")) problems.add("plural without other " + k);
        }
        StringBuilder sb = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!-- Generated by I18nTool; edit the TSV source. -->\n<resources>\n");
        for (Map.Entry<String, String> e : strings.entrySet()) {
            String v = e.getValue();
            boolean formatted = !placeholders(v).isEmpty();
            String prob = validateFormat(v, formatted);
            if (prob != null) problems.add(e.getKey() + ": " + prob);
            sb.append("    <string name=\"").append(e.getKey()).append('"');
            if (!formatted && v.contains("%")) sb.append(" formatted=\"false\"");
            sb.append('>').append(xmlValue(v, true)).append("</string>\n");
        }
        for (Map.Entry<String, LinkedHashMap<String, String>> e : plurals.entrySet()) {
            sb.append("    <plurals name=\"").append(e.getKey()).append("\">\n");
            for (Map.Entry<String, String> q : e.getValue().entrySet()) {
                String prob = validateFormat(q.getValue(), true);
                if (prob != null) problems.add(e.getKey() + "#" + q.getKey() + ": " + prob);
                sb.append("        <item quantity=\"").append(q.getKey()).append("\">").append(xmlValue(q.getValue(), true)).append("</item>\n");
            }
            sb.append("    </plurals>\n");
        }
        sb.append("</resources>\n");
        if (!problems.isEmpty()) {
            for (String p : problems) System.out.println("PROBLEM " + tsv.getFileName() + ": " + p);
            System.exit(2);
        }
        Files.createDirectories(out.getParent());
        Files.write(out, sb.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("wrote " + out + " (" + strings.size() + " strings, " + plurals.size() + " plurals)");
    }

    public static void main(String[] a) throws Exception {
        if (a[0].equals("xml")) {
            buildXml(Paths.get(a[1]), Paths.get(a[2]), a.length > 3 ? Paths.get(a[3]) : null);
            return;
        }
        if (!a[0].equals("convert")) throw new IllegalArgumentException(a[0]);
        Path kt = Paths.get(a[1]);
        Path reg = Paths.get(a[2]);
        Path skip = Paths.get(a[3]);
        dry = a[4].equals("dry");
        if (a.length > 6) { rangeFrom = Integer.parseInt(a[5]); rangeTo = Integer.parseInt(a[6]); }
        src = new String(Files.readAllBytes(kt), StandardCharsets.UTF_8);
        if (src.startsWith("\uFEFF")) src = src.substring(1);
        List<Integer> ls = new ArrayList<>();
        ls.add(0);
        for (int i = 0; i < src.length(); i++) if (src.charAt(i) == '\n') ls.add(i + 1);
        lineStarts = ls.stream().mapToInt(Integer::intValue).toArray();
        loadRegistry(reg);
        if (Files.exists(skip)) {
            for (String line : Files.readAllLines(skip, StandardCharsets.UTF_8)) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int colon = line.indexOf(':');
                if (colon < 0) skipLines.add(Integer.parseInt(line.substring(1)));
                else skipSubs.computeIfAbsent(Integer.parseInt(line.substring(1, colon)), k -> new ArrayList<>()).add(line.substring(colon + 1));
            }
        }
        String result = rewrite(0, src.length());
        System.out.print(report);
        System.out.println("# converted: " + converted);
        if (!dry) {
            result = ensureImports(result);
            Files.write(kt, result.getBytes(StandardCharsets.UTF_8));
            saveRegistry(reg);
        }
    }
}
