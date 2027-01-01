package com.liteclient.script;

import com.liteclient.gui.PolyUI;
import com.liteclient.hud.HudTracker;
import com.liteclient.hud.LiteMediaController;
import com.liteclient.hud.LitePhotoMode;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public final class LiteScriptEngine {
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("liteclient_scripts");
    private static final int MAX_STEPS = 2000;

    public static final class ScriptEntry {
        public final String name;
        public boolean enabled;
        public String source, error = "";
        public Program program;
        public final Map<String, Object> env = new HashMap<>();
        public final Map<String, Long> cooldowns = new HashMap<>();
        public ScriptEntry(String n, boolean en, String src) { this.name = n; this.enabled = en; this.source = src; }
    }

    private enum TK { EOF, NUM, STR, ID, LB, RB, LP, RP, SEMI, COMMA, OP }
    private record Tok(TK k, String s, int line) {}

    private interface Stmt {}
    private interface Expr {}
    private record BlockStmt(List<Stmt> list) implements Stmt {}
    private record AssignStmt(String name, Expr val) implements Stmt {}
    private record IfStmt(Expr cond, Stmt thenB, Stmt elseB) implements Stmt {}
    private record WhileStmt(Expr cond, Stmt body) implements Stmt {}
    private record ReturnStmt(Expr val) implements Stmt {}
    private record ExprStmt(Expr e) implements Stmt {}
    private record LitExpr(Object v) implements Expr {}
    private record VarExpr(String name) implements Expr {}
    private record UnaryExpr(String op, Expr e) implements Expr {}
    private record BinExpr(String op, Expr l, Expr r) implements Expr {}
    private record CallExpr(String name, List<Expr> args) implements Expr {}

    public static final class Program {
        final List<Stmt> top = new ArrayList<>();
        final List<Stmt> onTick = new ArrayList<>();
        final List<Stmt> onJoin = new ArrayList<>();
        final List<Stmt> onDeath = new ArrayList<>();
        final List<String> hudTitles = new ArrayList<>();
        final List<Stmt> hudBodies = new ArrayList<>();
        final List<String> chatFilters = new ArrayList<>();
        final List<Stmt> chatBodies = new ArrayList<>();
        final List<Integer> keyCodes = new ArrayList<>();
        final List<Stmt> keyBodies = new ArrayList<>();
    }

    private static List<Tok> tokenize(String src) {
        List<Tok> out = new ArrayList<>();
        int i = 0, n = src.length(), line = 1;
        while (i < n) {
            char c = src.charAt(i);
            if (c == '\n') { line++; i++; continue; }
            if (Character.isWhitespace(c)) { i++; continue; }
            if (c == '/' && i + 1 < n && src.charAt(i + 1) == '/') { while (i < n && src.charAt(i) != '\n') i++; continue; }
            if (c == '"') {
                int ln = line; i++; StringBuilder sb = new StringBuilder();
                while (i < n && src.charAt(i) != '"') {
                    char sc = src.charAt(i++);
                    if (sc == '\n') { line++; break; }
                    if (sc == '\\' && i < n) { char nx = src.charAt(i++); sb.append(nx == 'n' ? '\n' : nx); }
                    else sb.append(sc);
                }
                if (i >= n || src.charAt(i) != '"') throw new RuntimeException("Line " + ln + ": Unclosed string");
                i++; out.add(new Tok(TK.STR, sb.toString(), ln)); continue;
            }
            if ((c >= '0' && c <= '9') || (c == '.' && i + 1 < n && Character.isDigit(src.charAt(i + 1)))) {
                int s = i; while (i < n && (Character.isDigit(src.charAt(i)) || src.charAt(i) == '.')) i++;
                out.add(new Tok(TK.NUM, src.substring(s, i), line)); continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int s = i; while (i < n && (Character.isLetterOrDigit(src.charAt(i)) || src.charAt(i) == '_')) i++;
                out.add(new Tok(TK.ID, src.substring(s, i), line)); continue;
            }
            if (i + 1 < n) {
                String two = src.substring(i, i + 2);
                if (two.equals("==") || two.equals("!=") || two.equals("<=") || two.equals(">=") || two.equals("&&") || two.equals("||")) {
                    out.add(new Tok(TK.OP, two, line)); i += 2; continue;
                }
            }
            TK k = switch (c) {
                case '{' -> TK.LB; case '}' -> TK.RB; case '(' -> TK.LP; case ')' -> TK.RP;
                case ';' -> TK.SEMI; case ',' -> TK.COMMA; default -> TK.OP;
            };
            if (k == TK.OP && "+-*/%<>!=".indexOf(c) < 0) throw new RuntimeException("Line " + line + ": Unexpected '" + c + "'");
            out.add(new Tok(k, String.valueOf(c), line)); i++;
        }
        out.add(new Tok(TK.EOF, "", line));
        return out;
    }

    private static final class Parser {
        final List<Tok> t; int p = 0;
        Parser(List<Tok> t) { this.t = t; }
        Tok peek() { return t.get(p); }
        Tok next() { return t.get(p++); }
        boolean at(TK k) { return peek().k == k; }
        boolean atOp(String op) { return peek().k == TK.OP && peek().s.equals(op); }
        boolean eat(TK k) { if (at(k)) { p++; return true; } return false; }
        Tok req(TK k, String msg) { if (!at(k)) throw new RuntimeException("Line " + peek().line + ": Expected " + msg); return next(); }

        Program parseProgram() {
            Program prog = new Program();
            while (!at(TK.EOF)) {
                while (eat(TK.SEMI)) {}
                if (at(TK.EOF)) break;
                if (at(TK.ID)) {
                    String kw = peek().s;
                    if (kw.equals("onTick") || kw.equals("onJoin") || kw.equals("onDeath") || kw.equals("onHud") || kw.equals("onChat") || kw.equals("onKey")) {
                        next(); parseEvent(prog, kw); continue;
                    }
                }
                prog.top.add(parseStmt());
            }
            return prog;
        }

        void parseEvent(Program prog, String kw) {
            String arg = "";
            if (eat(TK.LP)) {
                if (!at(TK.RP)) arg = req(TK.STR, "string").s;
                req(TK.RP, "')'");
            }
            Stmt body = parseBlock();
            switch (kw) {
                case "onTick" -> prog.onTick.add(body);
                case "onJoin" -> prog.onJoin.add(body);
                case "onDeath" -> prog.onDeath.add(body);
                case "onHud" -> { prog.hudTitles.add(arg.isEmpty() ? "Script HUD" : arg); prog.hudBodies.add(body); }
                case "onChat" -> { prog.chatFilters.add(arg.toLowerCase(Locale.ROOT)); prog.chatBodies.add(body); }
                case "onKey" -> { int kc = resolveKey(arg); if (kc < 0) throw new RuntimeException("Unknown key: " + arg); prog.keyCodes.add(kc); prog.keyBodies.add(body); }
            }
        }

        Stmt parseBlock() {
            req(TK.LB, "'{'");
            List<Stmt> st = new ArrayList<>();
            while (!at(TK.RB) && !at(TK.EOF)) { while (eat(TK.SEMI)) {} if (at(TK.RB)) break; st.add(parseStmt()); }
            req(TK.RB, "'}'");
            return new BlockStmt(st);
        }

        Stmt parseStmt() {
            if (at(TK.LB)) return parseBlock();
            if (at(TK.ID)) {
                String kw = peek().s;
                if (kw.equals("let")) { next(); String nm = req(TK.ID, "name").s; reqOp("="); Expr v = parseExpr(); eat(TK.SEMI); return new AssignStmt(nm, v); }
                if (kw.equals("if")) { next(); req(TK.LP, "'('"); Expr c = parseExpr(); req(TK.RP, "')'"); Stmt tb = parseBlock(); Stmt eb = (at(TK.ID) && peek().s.equals("else")) ? parseElse() : null; return new IfStmt(c, tb, eb); }
                if (kw.equals("while")) { next(); req(TK.LP, "'('"); Expr c = parseExpr(); req(TK.RP, "')'"); return new WhileStmt(c, parseBlock()); }
                if (kw.equals("return")) { next(); Expr v = (at(TK.SEMI) || at(TK.RB)) ? new LitExpr("") : parseExpr(); eat(TK.SEMI); return new ReturnStmt(v); }
                if (p + 1 < t.size() && t.get(p + 1).k == TK.OP && t.get(p + 1).s.equals("=")) { String nm = next().s; next(); Expr v = parseExpr(); eat(TK.SEMI); return new AssignStmt(nm, v); }
            }
            Expr e = parseExpr(); eat(TK.SEMI); return new ExprStmt(e);
        }
        Stmt parseElse() { next(); return (at(TK.ID) && peek().s.equals("if")) ? parseStmt() : parseBlock(); }
        void reqOp(String op) { if (!atOp(op)) throw new RuntimeException("Line " + peek().line + ": Expected '" + op + "'"); next(); }

        Expr parseExpr() { return parseOr(); }
        Expr parseOr() { Expr l = parseAnd(); while (atOp("||")) { next(); l = new BinExpr("||", l, parseAnd()); } return l; }
        Expr parseAnd() { Expr l = parseEq(); while (atOp("&&")) { next(); l = new BinExpr("&&", l, parseEq()); } return l; }
        Expr parseEq() { Expr l = parseCmp(); while (atOp("==") || atOp("!=")) { String op = next().s; l = new BinExpr(op, l, parseCmp()); } return l; }
        Expr parseCmp() { Expr l = parseAdd(); while (atOp("<") || atOp("<=") || atOp(">") || atOp(">=")) { String op = next().s; l = new BinExpr(op, l, parseAdd()); } return l; }
        Expr parseAdd() { Expr l = parseMul(); while (atOp("+") || atOp("-")) { String op = next().s; l = new BinExpr(op, l, parseMul()); } return l; }
        Expr parseMul() { Expr l = parseUn(); while (atOp("*") || atOp("/") || atOp("%")) { String op = next().s; l = new BinExpr(op, l, parseUn()); } return l; }
        Expr parseUn() { if (atOp("-") || atOp("!")) return new UnaryExpr(next().s, parseUn()); return parseAtom(); }
        Expr parseAtom() {
            Tok tk = peek();
            if (eat(TK.LP)) { Expr e = parseExpr(); req(TK.RP, "')'"); return e; }
            if (eat(TK.NUM)) return new LitExpr(Double.parseDouble(tk.s));
            if (eat(TK.STR)) return new LitExpr(tk.s);
            if (eat(TK.ID)) {
                if (tk.s.equals("true")) return new LitExpr(Boolean.TRUE);
                if (tk.s.equals("false")) return new LitExpr(Boolean.FALSE);
                if (eat(TK.LP)) {
                    List<Expr> args = new ArrayList<>();
                    if (!at(TK.RP)) { do { args.add(parseExpr()); } while (eat(TK.COMMA)); }
                    req(TK.RP, "')'");
                    return new CallExpr(tk.s, args);
                }
                return new VarExpr(tk.s);
            }
            throw new RuntimeException("Line " + tk.line + ": Unexpected '" + tk.s + "'");
        }
    }

    private static final class Ctx {
        final ScriptEntry sc; final Minecraft mc; final String chatLine;
        int steps = 0; boolean returned = false; Object retVal = "";
        Ctx(ScriptEntry s, Minecraft m, String c) { this.sc = s; this.mc = m; this.chatLine = c; }
    }

    private static void runStmt(Stmt s, Ctx c) {
        if (c.returned || ++c.steps > MAX_STEPS) return;
        if (s instanceof BlockStmt b) { for (Stmt st : b.list) { runStmt(st, c); if (c.returned || c.steps > MAX_STEPS) break; } }
        else if (s instanceof AssignStmt a) { c.sc.env.put(a.name, eval(a.val, c)); }
        else if (s instanceof IfStmt i) { if (asBool(eval(i.cond, c))) runStmt(i.thenB, c); else if (i.elseB != null) runStmt(i.elseB, c); }
        else if (s instanceof WhileStmt w) { int g = 0; while (asBool(eval(w.cond, c)) && !c.returned && c.steps <= MAX_STEPS && g++ < 400) runStmt(w.body, c); }
        else if (s instanceof ReturnStmt r) { c.retVal = eval(r.val, c); c.returned = true; }
        else if (s instanceof ExprStmt e) { eval(e.e, c); }
    }

    private static Object eval(Expr e, Ctx c) {
        if (++c.steps > MAX_STEPS) return 0.0;
        if (e instanceof LitExpr l) return l.v;
        if (e instanceof VarExpr v) return resolveVar(v.name, c);
        if (e instanceof UnaryExpr u) { Object v = eval(u.e, c); return u.op.equals("!") ? !asBool(v) : -asNum(v); }
        if (e instanceof BinExpr b) {
            if (b.op.equals("&&")) return asBool(eval(b.l, c)) && asBool(eval(b.r, c));
            if (b.op.equals("||")) return asBool(eval(b.l, c)) || asBool(eval(b.r, c));
            Object l = eval(b.l, c), r = eval(b.r, c);
            return switch (b.op) {
                case "+" -> (l instanceof String || r instanceof String) ? asStr(l) + asStr(r) : asNum(l) + asNum(r);
                case "-" -> asNum(l) - asNum(r);
                case "*" -> asNum(l) * asNum(r);
                case "/" -> { double d = asNum(r); yield d == 0.0 ? 0.0 : asNum(l) / d; }
                case "%" -> { double d = asNum(r); yield d == 0.0 ? 0.0 : asNum(l) % d; }
                case "<" -> asNum(l) < asNum(r); case "<=" -> asNum(l) <= asNum(r);
                case ">" -> asNum(l) > asNum(r); case ">=" -> asNum(l) >= asNum(r);
                case "==" -> (l instanceof String || r instanceof String) ? asStr(l).equals(asStr(r)) : (l instanceof Boolean || r instanceof Boolean) ? asBool(l) == asBool(r) : Math.abs(asNum(l) - asNum(r)) < 1e-6;
                default -> (l instanceof String || r instanceof String) ? !asStr(l).equals(asStr(r)) : (l instanceof Boolean || r instanceof Boolean) ? asBool(l) != asBool(r) : Math.abs(asNum(l) - asNum(r)) >= 1e-6;
            };
        }
        if (e instanceof CallExpr f) return callFunc(f.name, f.args, c);
        return "";
    }

    private static Object resolveVar(String n, Ctx c) {
        if (c.sc.env.containsKey(n)) return c.sc.env.get(n);
        Minecraft mc = c.mc;
        if ("fps".equals(n)) return (double) mc.getFps();
        if ("tps".equals(n)) return HudTracker.getTps();
        if ("cps".equals(n)) return (double) (HudTracker.getLeftCps() + HudTracker.getRightCps());
        if ("lmb".equals(n)) return (double) HudTracker.getLeftCps();
        if ("rmb".equals(n)) return (double) HudTracker.getRightCps();
        if ("combo".equals(n)) return (double) HudTracker.getCombo();
        if ("ticks".equals(n)) return (double) tickCounter;
        if ("chat".equals(n)) return c.chatLine;
        if ("player".equals(n)) return mc.getUser().getName();
        if ("server".equals(n)) { ServerData s = mc.getCurrentServer(); return s != null ? s.ip : "Singleplayer"; }
        if (mc.player == null) return 0.0;
        return switch (n) {
            case "hp" -> (double) mc.player.getHealth();
            case "maxHp" -> (double) mc.player.getMaxHealth();
            case "food" -> (double) mc.player.getFoodData().getFoodLevel();
            case "armor" -> (double) mc.player.getArmorValue();
            case "xpLevel" -> (double) mc.player.experienceLevel;
            case "x" -> (double) mc.player.getBlockX();
            case "y" -> (double) mc.player.getBlockY();
            case "z" -> (double) mc.player.getBlockZ();
            case "yaw" -> (double) mc.player.getYRot();
            case "pitch" -> (double) mc.player.getXRot();
            case "speed" -> Math.hypot(mc.player.getX() - mc.player.xo, mc.player.getZ() - mc.player.zo) * 20.0;
            case "sprinting" -> mc.player.isSprinting();
            case "sneaking" -> mc.player.isShiftKeyDown();
            case "onFire" -> mc.player.isOnFire();
            case "inWater" -> mc.player.isInWater();
            case "flying" -> mc.player.getAbilities().flying;
            case "ping" -> {
                if (mc.getConnection() == null) yield 0.0;
                PlayerInfo pi = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                yield pi != null ? (double) pi.getLatency() : 0.0;
            }
            case "biome" -> mc.level == null ? "" : mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse("");
            case "dimension" -> mc.level == null ? "" : mc.level.dimension().identifier().getPath();
            default -> 0.0;
        };
    }

    private static Object callFunc(String fn, List<Expr> rawArgs, Ctx c) {
        List<Object> a = new ArrayList<>(rawArgs.size());
        for (Expr ex : rawArgs) a.add(eval(ex, c));
        Minecraft mc = c.mc;
        return switch (fn) {
            case "msg" -> { if (!a.isEmpty() && mc.gui != null && mc.gui.hud != null) mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[Script] " + asStr(a.get(0))).withStyle(ChatFormatting.AQUA)); yield true; }
            case "say" -> { if (!a.isEmpty() && mc.getConnection() != null) mc.getConnection().sendChat(asStr(a.get(0))); yield true; }
            case "cmd" -> { if (!a.isEmpty() && mc.getConnection() != null) { String s = asStr(a.get(0)); mc.getConnection().sendCommand(s.startsWith("/") ? s.substring(1) : s); } yield true; }
            case "toast" -> { LitePhotoMode.showToast(a.size() > 0 ? asStr(a.get(0)) : "Script", a.size() > 1 ? asStr(a.get(1)) : ""); yield true; }
            case "clearChat" -> { if (mc.gui != null && mc.gui.hud != null) mc.gui.hud.getChat().clearMessages(false); yield true; }
            case "cooldown" -> {
                String k = a.size() > 0 ? asStr(a.get(0)) : "d"; long ticks = a.size() > 1 ? Math.max(1L, Math.round(asNum(a.get(1)))) : 20L;
                long next = c.sc.cooldowns.getOrDefault(k, 0L);
                if (tickCounter >= next) { c.sc.cooldowns.put(k, tickCounter + ticks); yield true; }
                yield false;
            }
            case "playMcTrack" -> {
                String q = a.isEmpty() ? "" : asStr(a.get(0)).toLowerCase(Locale.ROOT);
                for (int i = 0; i < LiteMediaController.getMcTrackCount(); i++) {
                    if (LiteMediaController.getMcTrackName(i).toLowerCase(Locale.ROOT).contains(q)) { LiteMediaController.playMcTrack(mc, i); yield true; }
                }
                yield false;
            }
            case "setTheme" -> {
                if (!a.isEmpty()) {
                    try {
                        String hx = asStr(a.get(0)).replace("#", "").trim();
                        int rgb = Integer.parseInt(hx, 16) & 0xFFFFFF;
                        com.liteclient.config.LiteConfig lc = com.liteclient.config.LiteConfig.get();
                        lc.themeAccent = rgb; PolyUI.applyTheme(rgb, lc.themeBg, lc.themeBackdropGlow);
                    } catch (Throwable ignored) {}
                }
                yield true;
            }
            case "round" -> a.isEmpty() ? 0.0 : (double) Math.round(asNum(a.get(0)));
            case "floor" -> a.isEmpty() ? 0.0 : Math.floor(asNum(a.get(0)));
            case "abs" -> a.isEmpty() ? 0.0 : Math.abs(asNum(a.get(0)));
            case "min" -> a.size() < 2 ? 0.0 : Math.min(asNum(a.get(0)), asNum(a.get(1)));
            case "max" -> a.size() < 2 ? 0.0 : Math.max(asNum(a.get(0)), asNum(a.get(1)));
            case "len" -> a.isEmpty() ? 0.0 : (double) asStr(a.get(0)).length();
            case "contains" -> a.size() >= 2 && asStr(a.get(0)).toLowerCase(Locale.ROOT).contains(asStr(a.get(1)).toLowerCase(Locale.ROOT));
            case "lower" -> a.isEmpty() ? "" : asStr(a.get(0)).toLowerCase(Locale.ROOT);
            case "str" -> a.isEmpty() ? "" : asStr(a.get(0));
            case "random" -> a.isEmpty() ? ThreadLocalRandom.current().nextDouble() : (double) ThreadLocalRandom.current().nextInt(Math.max(1, (int) asNum(a.get(0))));
            default -> 0.0;
        };
    }

    private static double asNum(Object v) { if (v instanceof Number n) return n.doubleValue(); if (v instanceof Boolean b) return b ? 1.0 : 0.0; try { return Double.parseDouble(String.valueOf(v)); } catch (Exception e) { return 0.0; } }
    private static boolean asBool(Object v) { if (v instanceof Boolean b) return b; if (v instanceof Number n) return n.doubleValue() != 0.0; return v != null && !String.valueOf(v).isEmpty(); }
    private static String asStr(Object v) {
        if (v == null) return "";
        if (v instanceof Double d) {
            if (Math.abs(d - Math.rint(d)) < 1e-6) return String.valueOf(Math.round(d));
            return String.format(Locale.ROOT, "%.2f", d);
        }
        return String.valueOf(v);
    }

    private static final List<ScriptEntry> SCRIPTS = new ArrayList<>();
    private static final Map<Integer, Boolean> PREV_KEYS = new HashMap<>();
    private static boolean loaded = false, wasInWorld = false, wasDead = false;
    private static long tickCounter = 0L;
    private static int chatDepth = 0;

    public static synchronized void loadAll() {
        loaded = true;
        SCRIPTS.clear();
        try {
            boolean fresh = !Files.isDirectory(DIR);
            Files.createDirectories(DIR);
            if (fresh) {
                Files.writeString(DIR.resolve("LowHpAlert.lite"), template(0));
                Files.writeString(DIR.resolve("CustomHud.lite.off"), template(1));
                Files.writeString(DIR.resolve("DeathMarker.lite"), template(2));
            }
            List<Path> paths = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(DIR)) {
                for (Path p : ds) {
                    String fn = p.getFileName().toString();
                    if (Files.isRegularFile(p) && (fn.endsWith(".lite") || fn.endsWith(".lite.off"))) paths.add(p);
                }
            }
            paths.sort(Comparator.comparing(p -> p.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
            for (Path p : paths) {
                String fn = p.getFileName().toString();
                boolean en = fn.endsWith(".lite");
                String name = en ? fn.substring(0, fn.length() - 5) : fn.substring(0, fn.length() - 9);
                ScriptEntry se = new ScriptEntry(name, en, Files.readString(p));
                compile(se);
                SCRIPTS.add(se);
            }
        } catch (Throwable ignored) {}
    }

    public static String template(int idx) {
        return switch (idx % 4) {
            case 0 -> "// Toast alert when HP is low\nonTick {\n  if (hp <= 6 && cooldown(\"hp\", 80)) {\n    toast(\"Low HP!\", \"HP: \" + hp + \" / \" + maxHp)\n  }\n}\n";
            case 1 -> "// Live custom HUD card\nonHud(\"My HUD\") {\n  return \"XYZ: \" + x + \", \" + y + \", \" + z + \" | \" + biome\n}\n";
            case 2 -> "// Prints exact death coordinates\nonDeath {\n  msg(\"Died at \" + x + \", \" + y + \", \" + z + \" (\" + dimension + \")\")\n}\n";
            default -> "// Auto-reply when someone joins\nonChat(\"joined the game\") {\n  if (cooldown(\"wb\", 100)) { say(\"wb!\") }\n}\n";
        };
    }

    public static synchronized List<ScriptEntry> list() { if (!loaded) loadAll(); return SCRIPTS; }

    public static void compile(ScriptEntry se) {
        se.error = ""; se.program = null; se.env.clear(); se.cooldowns.clear();
        try { se.program = new Parser(tokenize(se.source)).parseProgram(); }
        catch (Throwable t) { se.error = t.getMessage() != null ? t.getMessage() : "Syntax error"; }
    }

    public static synchronized void saveScript(ScriptEntry se, String newName, String code) {
        String clean = newName.replaceAll("[^a-zA-Z0-9_-]", "").trim();
        if (clean.isEmpty()) clean = se.name;
        try {
            Files.deleteIfExists(DIR.resolve(se.name + ".lite"));
            Files.deleteIfExists(DIR.resolve(se.name + ".lite.off"));
            Path out = DIR.resolve(clean + (se.enabled ? ".lite" : ".lite.off"));
            Files.writeString(out, code);
            se.source = code;
            if (!clean.equals(se.name)) { loadAll(); return; }
            compile(se);
        } catch (Throwable t) { se.error = "Save failed"; }
    }

    public static synchronized ScriptEntry createNew(String rawName, String code) {
        String base = rawName.replaceAll("[^a-zA-Z0-9_-]", "").trim();
        if (base.isEmpty()) base = "Script";
        String clean = base;
        int n = 2;
        while (Files.exists(DIR.resolve(clean + ".lite")) || Files.exists(DIR.resolve(clean + ".lite.off"))) clean = base + (n++);
        ScriptEntry se = new ScriptEntry(clean, true, code);
        compile(se);
        try { Files.createDirectories(DIR); Files.writeString(DIR.resolve(clean + ".lite"), code); } catch (Throwable ignored) {}
        SCRIPTS.add(se);
        return se;
    }

    public static synchronized void toggle(ScriptEntry se) {
        se.enabled = !se.enabled;
        saveScript(se, se.name, se.source);
    }

    public static synchronized void delete(ScriptEntry se) {
        try { Files.deleteIfExists(DIR.resolve(se.name + ".lite")); Files.deleteIfExists(DIR.resolve(se.name + ".lite.off")); } catch (Throwable ignored) {}
        SCRIPTS.remove(se);
    }

    public static void runTopOnce(Minecraft mc, ScriptEntry se) {
        compile(se);
        if (se.program != null && mc != null) {
            Ctx c = new Ctx(se, mc, "");
            for (Stmt st : se.program.top) runStmt(st, c);
        }
    }

    public static synchronized void tick(Minecraft mc) {
        if (!loaded) loadAll();
        tickCounter++;
        boolean inWorld = mc.player != null && mc.level != null;
        boolean justJoined = inWorld && !wasInWorld;
        wasInWorld = inWorld;
        if (!inWorld) { wasDead = false; return; }
        boolean deadNow = mc.player.getHealth() <= 0.0f;
        boolean justDied = deadNow && !wasDead;
        wasDead = deadNow;

        boolean noScreen = mc.gui.screen() == null;
        for (ScriptEntry se : SCRIPTS) {
            if (!se.enabled || se.program == null) continue;
            if (justJoined) for (Stmt s : se.program.onJoin) runStmt(s, new Ctx(se, mc, ""));
            if (justDied) for (Stmt s : se.program.onDeath) runStmt(s, new Ctx(se, mc, ""));
            for (Stmt s : se.program.onTick) runStmt(s, new Ctx(se, mc, ""));
            if (noScreen) {
                for (int i = 0; i < se.program.keyCodes.size(); i++) {
                    int kc = se.program.keyCodes.get(i);
                    boolean down = InputConstants.isKeyDown(mc.getWindow(), kc);
                    boolean prev = PREV_KEYS.getOrDefault(kc, false);
                    if (down && !prev) runStmt(se.program.keyBodies.get(i), new Ctx(se, mc, ""));
                }
            }
        }
        if (noScreen) {
            for (ScriptEntry se : SCRIPTS) if (se.enabled && se.program != null) for (int kc : se.program.keyCodes) PREV_KEYS.put(kc, InputConstants.isKeyDown(mc.getWindow(), kc));
        }
    }

    public static synchronized void onChat(Minecraft mc, String line) {
        if (!loaded || mc == null || line == null || chatDepth > 0) return;
        chatDepth++;
        try {
            String low = line.toLowerCase(Locale.ROOT);
            for (ScriptEntry se : SCRIPTS) {
                if (!se.enabled || se.program == null) continue;
                for (int i = 0; i < se.program.chatFilters.size(); i++) {
                    String f = se.program.chatFilters.get(i);
                    if (f.isEmpty() || low.contains(f)) runStmt(se.program.chatBodies.get(i), new Ctx(se, mc, line));
                }
            }
        } finally { chatDepth--; }
    }

    public static synchronized void renderHuds(GuiGraphicsExtractor g, Minecraft mc, int alpha) {
        if (!loaded || mc.player == null) return;
        int y = 256;
        for (ScriptEntry se : SCRIPTS) {
            if (!se.enabled || se.program == null) continue;
            for (int i = 0; i < se.program.hudBodies.size(); i++) {
                Ctx c = new Ctx(se, mc, "");
                runStmt(se.program.hudBodies.get(i), c);
                String txt = asStr(c.retVal);
                if (txt.isEmpty()) continue;
                String full = se.program.hudTitles.get(i) + ": " + txt;
                int w = mc.font.width(full) + 18, h = 18;
                if (alpha > 0) {
                    PolyUI.drawCard(g, 8, y, w, h, 5, PolyUI.withAlpha(PolyUI.BG_BASE, alpha), PolyUI.withAlpha(PolyUI.ACCENT, 0x70), PolyUI.SHEEN, false);
                    g.fill(14, y + 8, 17, y + 11, PolyUI.ACCENT_HOVER);
                }
                g.text(mc.font, full, 20, y + 5, PolyUI.TEXT_PRIMARY, true);
                y += 22;
            }
        }
    }

    private static int resolveKey(String raw) {
        String k = raw.trim().toUpperCase(Locale.ROOT);
        if (k.length() == 1 && k.charAt(0) >= 'A' && k.charAt(0) <= 'Z') return GLFW.GLFW_KEY_A + (k.charAt(0) - 'A');
        if (k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') return GLFW.GLFW_KEY_0 + (k.charAt(0) - '0');
        if (k.startsWith("F") && k.length() <= 3) { try { int n = Integer.parseInt(k.substring(1)); if (n >= 1 && n <= 12) return GLFW.GLFW_KEY_F1 + (n - 1); } catch (Exception ignored) {} }
        return switch (k) { case "SPACE" -> GLFW.GLFW_KEY_SPACE; case "TAB" -> GLFW.GLFW_KEY_TAB; case "ENTER" -> GLFW.GLFW_KEY_ENTER; case "SHIFT" -> GLFW.GLFW_KEY_LEFT_SHIFT; case "ALT" -> GLFW.GLFW_KEY_LEFT_ALT; default -> -1; };
    }
}
