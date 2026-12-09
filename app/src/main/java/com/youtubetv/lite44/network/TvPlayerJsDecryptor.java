package com.youtubetv.lite44.network;

import android.net.Uri;
import android.util.Log;

import org.mozilla.javascript.Context;
import org.mozilla.javascript.ContextFactory;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Script;
import org.mozilla.javascript.Scriptable;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class TvPlayerJsDecryptor {
    private static final String TAG = "TvPlayerJsDecryptor";
    private static final long CACHE_TTL_MS = 6L * 60L * 60L * 1000L; // 6 giờ
    private static final String TV_USER_AGENT = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";
    private static final String EMBED_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36";

    private static final int MAX_N_CACHE_ENTRIES = 512;
    private static final int RHINO_INSTRUCTION_OBSERVER_THRESHOLD = 50_000;
    private static final long RHINO_MAX_EXECUTION_MS = 3_000L;

    private static final class DecryptionState {
        static final DecryptionState EMPTY = new DecryptionState(0, null, null, null, false, null, null, null, 0L);

        final int signatureTimestamp;
        final String sigJsSnippet;
        final String sigFnName;
        final Script sigCompiledScript;
        final boolean sigExpectsRawUriComponent;
        final String nJsSnippet;
        final String nFnName;
        final Script nCompiledScript;
        final long lastLoadedMs;

        DecryptionState(
                int signatureTimestamp,
                String sigJsSnippet,
                String sigFnName,
                Script sigCompiledScript,
                boolean sigExpectsRawUriComponent,
                String nJsSnippet,
                String nFnName,
                Script nCompiledScript,
                long lastLoadedMs) {
            this.signatureTimestamp = signatureTimestamp;
            this.sigJsSnippet = sigJsSnippet;
            this.sigFnName = sigFnName;
            this.sigCompiledScript = sigCompiledScript;
            this.sigExpectsRawUriComponent = sigExpectsRawUriComponent;
            this.nJsSnippet = nJsSnippet;
            this.nFnName = nFnName;
            this.nCompiledScript = nCompiledScript;
            this.lastLoadedMs = lastLoadedMs;
        }
    }

    private static final class BoundedContext extends Context {
        long startTimeMs;

        BoundedContext(ContextFactory factory) {
            super(factory);
        }
    }

    private static final ContextFactory BOUNDED_CONTEXT_FACTORY = new ContextFactory() {
        @Override
        protected Context makeContext() {
            BoundedContext cx = new BoundedContext(this);
            cx.setOptimizationLevel(-1);
            cx.setLanguageVersion(Context.VERSION_ES6);
            cx.setInstructionObserverThreshold(RHINO_INSTRUCTION_OBSERVER_THRESHOLD);
            return cx;
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            if (cx instanceof BoundedContext) {
                long elapsed = System.currentTimeMillis() - ((BoundedContext) cx).startTimeMs;
                if (elapsed > RHINO_MAX_EXECUTION_MS) {
                    throw new Error("Rhino execution timeout (" + elapsed + "ms)");
                }
            }
        }
    };

    private static TvPlayerJsDecryptor instance;
    private volatile DecryptionState state = DecryptionState.EMPTY;
    private final Map<String, String> nParamCache = new ConcurrentHashMap<>();

    public static synchronized TvPlayerJsDecryptor getInstance() {
        if (instance == null) {
            instance = new TvPlayerJsDecryptor();
        }
        return instance;
    }

    public int getSignatureTimestamp() {
        return state.signatureTimestamp;
    }

    /**
     * Tải và phân tích trang https://www.youtube.com/tv -> base.js trên luồng nền.
     * Chỉ giữ lại sts và đúng 2 đoạn JS nhỏ (< 5 KB), giải phóng ngay chuỗi base.js 2 MB.
     */
    public synchronized boolean ensureLoaded(OkHttpClient client) {
        DecryptionState cur = this.state;
        if (cur.signatureTimestamp > 0 && (cur.sigJsSnippet != null || cur.nJsSnippet != null)
                && (System.currentTimeMillis() - cur.lastLoadedMs) < CACHE_TTL_MS) {
            return true;
        }
        try {
            String jsPath = fetchPlayerJsPath(
                    client,
                    "https://www.youtube.com/tv",
                    TV_USER_AGENT,
                    "(/s/player/[a-zA-Z0-9_-]+/[^\"'\\\\]+?(?:tv-player-ias|base)\\.js)");
            String fetchUa = TV_USER_AGENT;
            if (jsPath == null) {
                jsPath = fetchPlayerJsPath(
                        client,
                        "https://www.youtube.com/embed/dQw4w9WgXcQ",
                        EMBED_USER_AGENT,
                        "(/s/player/[a-zA-Z0-9_-]+/[^\"'\\\\]+?base\\.js)");
                fetchUa = EMBED_USER_AGENT;
            }
            if (jsPath == null) {
                safeLogW("Không tìm thấy đường dẫn player JS trong /tv hoặc /embed");
                return false;
            }
            String jsUrl = jsPath.startsWith("http") ? jsPath : ("https://www.youtube.com" + jsPath);
            String playerJs = httpGet(client, jsUrl, fetchUa);
            if (playerJs == null || playerJs.isEmpty()) {
                return false;
            }

            return loadFromPlayerJs(playerJs);
        } catch (Throwable t) {
            safeLogW("Lỗi tải TV Player JS: " + t.getMessage());
            return false;
        }
    }

    /**
     * Trích xuất signatureTimestamp + hàm giải mã chữ ký & tham số n từ mã nguồn player JS.
     * Cho phép gọi trực tiếp từ unit test không cần mạng.
     */
    public synchronized boolean loadFromPlayerJs(String playerJs) {
        if (playerJs == null || playerJs.isEmpty()) {
            return false;
        }
        int parsedSts = 0;
        String parsedSigSnippet = null;
        String parsedSigFnName = null;
        boolean parsedSigRawUri = false;
        String parsedNSnippet = null;
        String parsedNFnName = null;

        // 1. Lấy signatureTimestamp (sts)
        Matcher stsMatcher = Pattern.compile("signatureTimestamp[:=]\\s*(\\d+)").matcher(playerJs);
        if (stsMatcher.find()) {
            parsedSts = Integer.parseInt(stsMatcher.group(1));
        }

        // 2. Ưu tiên trích XOR VM ở đầu tv-player-ias.js (player hiện đại), dự phòng regex cổ điển
        ExtractedFunctions extracted = new ExtractedFunctions();
        extractModernVmFunctions(playerJs, extracted);
        if (extracted.sigJsSnippet == null) {
            extractSigFunction(playerJs, extracted);
        }
        if (extracted.nJsSnippet == null) {
            extractNFunction(playerJs, extracted);
        }
        parsedSigSnippet = extracted.sigJsSnippet;
        parsedSigFnName = extracted.sigFnName;
        parsedSigRawUri = extracted.sigExpectsRawUriComponent;
        parsedNSnippet = extracted.nJsSnippet;
        parsedNFnName = extracted.nFnName;

        Script compiledSig = parsedSigSnippet != null ? compileSnippet(parsedSigSnippet, "yt_sig") : null;
        Script compiledN = null;
        if (parsedNSnippet != null) {
            if (parsedNSnippet.equals(parsedSigSnippet) && compiledSig != null) {
                compiledN = compiledSig;
            } else {
                compiledN = compileSnippet(parsedNSnippet, "yt_n");
            }
        }

        DecryptionState nextState = new DecryptionState(
                parsedSts,
                parsedSigSnippet,
                parsedSigFnName,
                compiledSig,
                parsedSigRawUri,
                parsedNSnippet,
                parsedNFnName,
                compiledN,
                System.currentTimeMillis());
        this.nParamCache.clear();
        this.state = nextState;
        safeLogI("Loaded player JS OK: sts=" + parsedSts
                + ", hasSig=" + (parsedSigSnippet != null) + ", hasN=" + (parsedNSnippet != null));
        return parsedSts > 0 || parsedSigSnippet != null || parsedNSnippet != null;
    }

    private static final class ExtractedFunctions {
        String sigJsSnippet;
        String sigFnName;
        boolean sigExpectsRawUriComponent;
        String nJsSnippet;
        String nFnName;
    }

    private static String fetchPlayerJsPath(OkHttpClient client, String pageUrl, String userAgent, String regex) {
        String html = httpGet(client, pageUrl, userAgent);
        if (html == null || html.isEmpty()) {
            return null;
        }
        String normalized = html.replace("\\/", "/");
        Matcher m = Pattern.compile(regex).matcher(normalized);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Giải mã một mục trong streamingData (hỗ trợ cả url trực tiếp lẫn signatureCipher)
     * và tự động biến đổi tham số n nếu có.
     */
    public String resolveStreamUrl(String directUrl, String signatureCipher) {
        DecryptionState snapshot = this.state;
        String url = directUrl;
        if ((url == null || url.isEmpty()) && signatureCipher != null && !signatureCipher.isEmpty()) {
            url = decryptSignatureCipher(signatureCipher, snapshot);
        }
        if (url == null || url.isEmpty()) {
            return null;
        }
        return transformNParamInUrl(url, snapshot);
    }

    private String decryptSignatureCipher(String cipher, DecryptionState snapshot) {
        try {
            Map<String, String> rawParams = parseRawQueryString(cipher);
            String rawUrl = rawParams.get("url");
            String rawS = rawParams.get("s");
            String rawSp = rawParams.get("sp");
            String baseUrl = rawUrl != null ? URLDecoder.decode(rawUrl, "UTF-8") : null;
            String sp = rawSp != null ? URLDecoder.decode(rawSp, "UTF-8") : "signature";
            if (baseUrl == null || rawS == null) {
                return baseUrl;
            }
            if (snapshot.sigJsSnippet == null || snapshot.sigFnName == null) {
                return null;
            }

            String sigInput = snapshot.sigExpectsRawUriComponent ? rawS : URLDecoder.decode(rawS, "UTF-8");
            String decodedSig = executeJsFunction(
                    snapshot.sigCompiledScript, snapshot.sigJsSnippet, snapshot.sigFnName, sigInput);
            if (decodedSig == null || decodedSig.isEmpty()) {
                return null;
            }
            String sep = baseUrl.contains("?") ? "&" : "?";
            return baseUrl + sep + sp + "=" + percentEncode(decodedSig);
        } catch (Throwable t) {
            safeLogW("Lỗi giải mã signatureCipher: " + t.getMessage());
            return null;
        }
    }

    private String transformNParamInUrl(String url, DecryptionState snapshot) {
        if (snapshot.nJsSnippet == null || snapshot.nFnName == null) {
            return url;
        }
        try {
            Matcher m = Pattern.compile("([?&])n=([^&]+)").matcher(url);
            if (!m.find()) {
                return url;
            }
            String rawEncodedN = m.group(2);
            String decodedInputN = URLDecoder.decode(rawEncodedN.replace("+", "%2B"), "UTF-8");
            String transformedN = nParamCache.get(decodedInputN);
            if (transformedN == null) {
                transformedN = executeJsFunction(
                        snapshot.nCompiledScript, snapshot.nJsSnippet, snapshot.nFnName, decodedInputN);
                if (transformedN != null && !transformedN.isEmpty() && !transformedN.startsWith("enhanced_except")) {
                    if (nParamCache.size() >= MAX_N_CACHE_ENTRIES) {
                        nParamCache.clear();
                    }
                    nParamCache.put(decodedInputN, transformedN);
                } else {
                    return url;
                }
            }
            return m.replaceFirst(m.group(1) + "n=" + Matcher.quoteReplacement(percentEncode(transformedN)));
        } catch (Throwable t) {
            safeLogW("Bỏ qua biến đổi tham số n: " + t.getMessage());
            return url;
        }
    }

    private static Script compileSnippet(String snippet, String sourceName) {
        if (snippet == null) {
            return null;
        }
        Context rhino = BOUNDED_CONTEXT_FACTORY.enterContext();
        try {
            if (rhino instanceof BoundedContext) {
                ((BoundedContext) rhino).startTimeMs = System.currentTimeMillis();
            }
            return rhino.compileString(snippet, sourceName, 1, null);
        } catch (Throwable t) {
            safeLogW("Rhino compile error (" + sourceName + "): " + t.getMessage());
            return null;
        } finally {
            Context.exit();
        }
    }

    private String executeJsFunction(Script compiled, String snippet, String fnName, String input) {
        if ((compiled == null && snippet == null) || fnName == null || input == null) {
            return null;
        }
        Context rhino = BOUNDED_CONTEXT_FACTORY.enterContext();
        try {
            if (rhino instanceof BoundedContext) {
                ((BoundedContext) rhino).startTimeMs = System.currentTimeMillis();
            }
            Scriptable scope = rhino.initSafeStandardObjects();
            if (compiled != null) {
                compiled.exec(rhino, scope);
            } else {
                rhino.evaluateString(scope, snippet, "yt_snippet", 1, null);
            }
            Object fnObj = scope.get(fnName, scope);
            if (fnObj instanceof Function) {
                Object res = ((Function) fnObj).call(rhino, scope, scope, new Object[] { input });
                return Context.toString(res);
            }
        } catch (Throwable t) {
            safeLogW("Rhino eval error (" + fnName + "): " + t.getMessage());
        } finally {
            Context.exit();
        }
        return null;
    }

    /**
     * Hỗ trợ cấu trúc XOR bytecode VM ở đầu tệp tv-player-ias.js (ví dụ player 21c1f4b5+):
     * - Bảng chuỗi var h="...".split(";") và khối hàm preamble ~13 KB trước Object.create
     * - Đối tượng Ra={...} (gần signatureCipher) cho hàm OQ giải mã s
     * - Hàm n-challenge bên trong preamble kèm biến bảo vệ typeof qaa===h[...]
     */
    private void extractModernVmFunctions(String js, ExtractedFunctions out) {
        try {
            int varStart = js.indexOf("var ");
            if (varStart < 0 || varStart > 512) {
                return;
            }
            int searchBound = Math.min(js.length(), 60000);
            Matcher endM = Pattern.compile(",([a-zA-Z0-9_$]+)=typeof Object\\.create==\"function\"")
                    .matcher(js.substring(0, searchBound));
            if (!endM.find()) {
                return;
            }
            int endIdx = endM.start();
            if (endIdx <= varStart) {
                return;
            }
            String preamble = js.substring(varStart, endIdx) + ";";

            Matcher hM = Pattern.compile("var ([a-zA-Z0-9_$]+)=\"([^\"]{200,})\"\\.split\\(\"([^\"]+)\"\\)")
                    .matcher(preamble);
            if (!hM.find()) {
                return;
            }
            String hName = hM.group(1);
            String[] hArr = hM.group(2).split(Pattern.quote(hM.group(3)));
            int nIdx = -1;
            int setIdx = -1;
            for (int i = 0; i < hArr.length; i++) {
                if ("n".equals(hArr[i])) {
                    nIdx = i;
                } else if ("set".equals(hArr[i])) {
                    setIdx = i;
                }
            }

            // 1. Trích đối tượng shuffle Ra và biểu thức giải mã sig từ hàm OQ
            String raBlock = "";
            Matcher raM = Pattern.compile("var\\s+([a-zA-Z0-9_$]+)\\s*=\\s*\\{").matcher(js);
            while (raM.find()) {
                String block = findBracedBlockStartingAt(js, raM.start(), js.indexOf('{', raM.start()), 2000);
                if (block != null && block.contains(hName + "[") && block.contains("%a[")) {
                    raBlock = block + ";";
                    break;
                }
            }

            String sigExpr = null;
            Matcher oqM = Pattern.compile(
                    "function [a-zA-Z0-9_$]+\\(a,b,c\\)\\{b=b===void 0\\?\"\":b;c=c===void 0\\?\"\":c;"
                            + "a=new [a-zA-Z0-9_$]+\\(a,!0\\);a\\.set\\(\"alr\",\"yes\"\\);c&&\\(c=([^;]+),a\\["
                            + Pattern.quote(hName) + "\\[\\d+\\]\\]\\(b,")
                    .matcher(js);
            if (oqM.find()) {
                sigExpr = oqM.group(1);
            }

            // 2. Trích hàm biến đổi tham số n và biến guard (ví dụ qaa)
            String guardDef = "";
            String nExpr = null;
            Matcher guardM = Pattern.compile(
                    "typeof ([a-zA-Z0-9_$]+)===" + Pattern.quote(hName) + "\\[([a-zA-Z0-9_$]+)\\^(\\d+)\\]")
                    .matcher(preamble);
            if (guardM.find() && nIdx >= 0 && setIdx >= 0) {
                String guardVar = guardM.group(1);
                Matcher gDefM = Pattern.compile("\\bvar " + Pattern.quote(guardVar) + "=[^;]+;").matcher(js);
                guardDef = gDefM.find() ? gDefM.group(0) : ("var " + guardVar + "=0;");

                int guardPos = guardM.start();
                String beforeGuard = preamble.substring(Math.max(0, guardPos - 3500), guardPos);
                Matcher nFnM = Pattern.compile("([a-zA-Z0-9_$]+)=function\\([^)]*\\)\\{var ([a-zA-Z0-9_$]+)=[^;]+;")
                        .matcher(beforeGuard);
                String nHostFn = null;
                while (nFnM.find()) {
                    nHostFn = nFnM.group(1);
                }

                if (nHostFn != null) {
                    Matcher eaCallM = Pattern.compile(
                            "([a-zA-Z0-9_$]+)=" + Pattern.quote(nHostFn)
                                    + "\\(([a-zA-Z0-9_$]+)\\^(\\d+),\\2\\^(\\d+),([a-zA-Z0-9_$]+)\\);"
                                    + "[a-zA-Z0-9_$]+\\[" + Pattern.quote(hName) + "\\[\\2\\^(\\d+)\\]\\]\\("
                                    + Pattern.quote(hName) + "\\[\\2\\^(\\d+)\\],\\1\\)")
                            .matcher(preamble);
                    while (eaCallM.find()) {
                        int x1 = Integer.parseInt(eaCallM.group(3));
                        int x2 = Integer.parseInt(eaCallM.group(4));
                        int xSet = Integer.parseInt(eaCallM.group(6));
                        int xN = Integer.parseInt(eaCallM.group(7));
                        int fVal = xN ^ nIdx;
                        if ((fVal ^ xSet) == setIdx) {
                            nExpr = nHostFn + "(" + (fVal ^ x1) + "," + (fVal ^ x2) + ",c)";
                            break;
                        }
                    }
                }
            }

            if (sigExpr != null || nExpr != null) {
                StringBuilder combined = new StringBuilder();
                combined.append("var window=this,self=this,globalThis=this;\n");
                if (!guardDef.isEmpty()) {
                    combined.append(guardDef).append('\n');
                }
                combined.append(preamble).append('\n');
                if (!raBlock.isEmpty()) {
                    combined.append(raBlock).append('\n');
                }
                if (sigExpr != null) {
                    combined.append("function __ytSig(c){try{return ").append(sigExpr)
                            .append(";}catch(e){return ").append(sigExpr.replace("(c)", "(encodeURIComponent(c))"))
                            .append(";}}\n");
                }
                if (nExpr != null) {
                    combined.append("function __ytN(c){return ").append(nExpr).append(";}\n");
                }
                String combinedScript = combined.toString();
                if (sigExpr != null) {
                    out.sigFnName = "__ytSig";
                    out.sigJsSnippet = combinedScript;
                    out.sigExpectsRawUriComponent = true;
                }
                if (nExpr != null) {
                    out.nFnName = "__ytN";
                    out.nJsSnippet = combinedScript;
                }
            }
        } catch (Throwable t) {
            safeLogW("Không trích được VM hiện đại: " + t.getMessage());
        }
    }

    private void extractSigFunction(String js, ExtractedFunctions out) {
        try {
            // Tìm tên hàm gọi giải mã chữ ký dạng: &&(b=XX(decodeURIComponent(b)))
            Matcher callMatcher = Pattern.compile(
                    "\\b[cs]\\s*&&\\s*[adf]\\.set\\([^,]+\\s*,\\s*encodeURIComponent\\(([a-zA-Z0-9_$]+)\\(")
                    .matcher(js);
            if (!callMatcher.find()) {
                return;
            }
            String fnName = callMatcher.group(1);
            String fnDecl = findFunctionDefinition(js, fnName);
            if (fnDecl == null) {
                return;
            }

            // Xác định tên tham số (ví dụ: a) để bỏ qua a.split/join của chuỗi
            String paramName = null;
            Matcher paramMatcher = Pattern.compile("\\(\\s*([a-zA-Z0-9_$]+)").matcher(fnDecl);
            if (paramMatcher.find()) {
                paramName = paramMatcher.group(1);
            }

            // Tìm object trợ giúp được hàm gọi (ví dụ: ab.cd(a, 12)), bỏ qua lời gọi trên chính tham số
            Matcher helperMatcher = Pattern.compile("([a-zA-Z0-9_$]+)\\.[a-zA-Z0-9_$]+\\(").matcher(fnDecl);
            StringBuilder snippet = new StringBuilder();
            while (helperMatcher.find()) {
                String helperName = helperMatcher.group(1);
                if (helperName.equals(paramName)) {
                    continue;
                }
                String objBlock = findVarObjectDefinition(js, helperName);
                if (objBlock != null) {
                    snippet.append(objBlock).append('\n');
                    break;
                }
            }
            snippet.append("function ").append(fnName).append(fnDecl.substring(fnDecl.indexOf('(')));
            out.sigFnName = fnName;
            out.sigJsSnippet = snippet.toString();
            out.sigExpectsRawUriComponent = false;
        } catch (Throwable t) {
            safeLogW("Không trích được hàm sig: " + t.getMessage());
        }
    }

    private void extractNFunction(String js, ExtractedFunctions out) {
        try {
            Matcher m = Pattern.compile(
                    "\\.get\\(\"n\"\\)\\)&&\\(b=([a-zA-Z0-9_$]+)(?:\\[(\\d+)\\])?\\(b\\)")
                    .matcher(js);
            if (!m.find()) {
                return;
            }
            String name = m.group(1);
            String idxStr = m.group(2);
            if (idxStr != null) {
                Matcher arrMatcher = Pattern.compile(
                        "var\\s+" + Pattern.quote(name) + "\\s*=\\s*\\[([a-zA-Z0-9$,_]+)\\]").matcher(js);
                if (arrMatcher.find()) {
                    String[] parts = arrMatcher.group(1).split(",");
                    int idx = Integer.parseInt(idxStr);
                    if (idx < parts.length) {
                        name = parts[idx].trim();
                    }
                }
            }
            String body = findFunctionDefinition(js, name);
            if (body != null) {
                out.nFnName = name;
                out.nJsSnippet = "var " + name + "=function" + body.substring(body.indexOf('(')) + ";";
            }
        } catch (Throwable t) {
            safeLogW("Không trích được hàm n: " + t.getMessage());
        }
    }

    private static String findVarObjectDefinition(String js, String varName) {
        Matcher m = Pattern.compile("var\\s+" + Pattern.quote(varName) + "\\s*=\\s*\\{").matcher(js);
        if (!m.find()) {
            return null;
        }
        int braceStart = js.indexOf('{', m.start());
        String block = findBracedBlockStartingAt(js, m.start(), braceStart, 8000);
        return block != null ? (block + ";") : null;
    }

    private static String findFunctionDefinition(String js, String fnName) {
        String quoted = Pattern.quote(fnName);
        Matcher m = Pattern.compile(
                "(?:function\\s+" + quoted + "|" + quoted + "\\s*=\\s*function)\\s*\\([^)]*\\)\\s*\\{")
                .matcher(js);
        if (!m.find()) {
            return null;
        }
        int start = m.start();
        int braceStart = js.indexOf('{', m.start());
        return findBracedBlockStartingAt(js, start, braceStart, 12000);
    }

    private static String findBracedBlockStartingAt(String js, int start, int braceStart, int maxLen) {
        if (braceStart < 0 || braceStart >= js.length()) {
            return null;
        }
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        int limit = Math.min(js.length(), braceStart + maxLen);
        for (int i = braceStart; i < limit; i++) {
            char c = js.charAt(i);
            if (quote != 0) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '/' && i + 1 < limit) {
                char next = js.charAt(i + 1);
                if (next == '/') {
                    int nl = js.indexOf('\n', i + 2);
                    if (nl < 0) break;
                    i = nl;
                } else if (next == '*') {
                    int endComment = js.indexOf("*/", i + 2);
                    if (endComment < 0) break;
                    i = endComment + 1;
                }
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return js.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    private static Map<String, String> parseRawQueryString(String qs) {
        Map<String, String> map = new HashMap<>();
        for (String pair : qs.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                map.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        return map;
    }

    private static String percentEncode(String value) {
        if (value == null) {
            return "";
        }
        try {
            String androidEncoded = Uri.encode(value);
            if (androidEncoded != null) {
                return androidEncoded;
            }
        } catch (Throwable ignored) {
        }
        try {
            return URLEncoder.encode(value, "UTF-8")
                    .replace("+", "%20")
                    .replace("%7E", "~");
        } catch (Throwable ignored) {
            return value;
        }
    }

    private static String httpGet(OkHttpClient client, String url, String userAgent) {
        Request req = new Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .build();
        try (Response resp = client.newCall(req).execute()) {
            if (resp.isSuccessful() && resp.body() != null) {
                return resp.body().string();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void safeLogI(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    private static void safeLogW(String msg) {
        try {
            Log.w(TAG, msg);
        } catch (Throwable ignored) {
        }
    }
}
