package web;

import com.google.gson.ExclusionStrategy;
import com.google.gson.FieldAttributes;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import controller.ApiController;
import graph.SocialGraph;
import service.GroupService;
import service.MessagingService;
import service.ModerationService;
import service.SocialNetworkService;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Web entry point.
 *
 *   POST /api/{method}  -> calls ApiController.{method}(...) with the JSON body as named arguments
 *   GET  /*             -> serves the front end from the "web" folder (index.html, style.css, api.js, app.js)
 *   GET  /health        -> "ok" (for Render's health check)
 *
 * Sessions: a random id in an HttpOnly cookie maps to one ApiController (= one logged-in user).
 */
public final class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    private static final String SID = "sid";
    private static final String SESSION_HEADER = "X-Session-Id";
    private static final long SESSION_TTL_MS = 7L * 24 * 3600 * 1000;   // idle sessions expire after 7 days
    private static final int MAX_BODY = 1024 * 1024;                     // 1 MB of JSON is plenty
    private static final Path WEB_ROOT =
            Paths.get(System.getenv().getOrDefault("WEB_DIR", "web")).toAbsolutePath().normalize();

    // Services are built ONCE and shared by every session (one in-memory graph for the whole site).
    private static SocialNetworkService SOCIAL;
    private static MessagingService MESSAGING;
    private static GroupService GROUPS;
    private static ModerationService MODERATION;

    // The services and the shared graph are not known to be thread-safe, so API calls run one at a time.
    // Fine for a first version; remove or narrow it once SocialGraph is made thread-safe.
    private static final ReentrantLock LOCK = new ReentrantLock();

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Map<String, Method> METHODS = new HashMap<>();

    private static final class Session {
        final ApiController api;
        volatile long last = System.currentTimeMillis();
        Session(ApiController api) { this.api = api; }
    }

    private static final ConcurrentHashMap<String, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Deque<Long>> ATTEMPTS = new ConcurrentHashMap<>();

    // ------------------------------------------------------------------ JSON

    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter().nullSafe())
            .registerTypeAdapter(LocalDate.class, new LocalDateAdapter().nullSafe())
            .registerTypeAdapter(Instant.class, new InstantAdapter().nullSafe())
            .registerTypeAdapter(Timestamp.class, new TimestampAdapter().nullSafe())
            .registerTypeAdapterFactory(new EnumFactory())
            // never send anything password-related to the browser
            .addSerializationExclusionStrategy(new ExclusionStrategy() {
                @Override public boolean shouldSkipField(FieldAttributes f) {
                    return f.getName().toLowerCase(Locale.ROOT).contains("password");
                }
                @Override public boolean shouldSkipClass(Class<?> c) { return false; }
            })
            .create();

    /** Database times are UTC; send them as ISO strings with "Z" so the browser shows local time. */
    private static final class LocalDateTimeAdapter extends TypeAdapter<LocalDateTime> {
        @Override public void write(JsonWriter out, LocalDateTime v) throws IOException { out.value(v + "Z"); }
        @Override public LocalDateTime read(JsonReader in) throws IOException {
            String s = in.nextString();
            try {
                return LocalDateTime.parse(s.endsWith("Z") ? s.substring(0, s.length() - 1) : s);
            } catch (RuntimeException e) {
                return OffsetDateTime.parse(s).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
            }
        }
    }

    private static final class LocalDateAdapter extends TypeAdapter<LocalDate> {
        @Override public void write(JsonWriter out, LocalDate v) throws IOException { out.value(v.toString()); }
        @Override public LocalDate read(JsonReader in) throws IOException { return LocalDate.parse(in.nextString()); }
    }

    private static final class InstantAdapter extends TypeAdapter<Instant> {
        @Override public void write(JsonWriter out, Instant v) throws IOException { out.value(v.toString()); }
        @Override public Instant read(JsonReader in) throws IOException { return Instant.parse(in.nextString()); }
    }

    private static final class TimestampAdapter extends TypeAdapter<Timestamp> {
        @Override public void write(JsonWriter out, Timestamp v) throws IOException { out.value(v.toInstant().toString()); }
        @Override public Timestamp read(JsonReader in) throws IOException { return Timestamp.from(Instant.parse(in.nextString())); }
    }

    /** Enums travel as the lowercase text of the model's toDb() / fromDb(), e.g. "friends", "hate_speech". */
    private static final class EnumFactory implements TypeAdapterFactory {
        @Override
        @SuppressWarnings("unchecked")
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            Class<?> raw = type.getRawType();
            if (!Enum.class.isAssignableFrom(raw) || raw == Enum.class) {
                return null;
            }
            final Class<?> enumClass = raw.isEnum() ? raw : raw.getSuperclass();
            return (TypeAdapter<T>) new TypeAdapter<Object>() {
                @Override public void write(JsonWriter out, Object value) throws IOException {
                    if (value == null) {
                        out.nullValue();
                    } else {
                        out.value(enumText((Enum<?>) value));
                    }
                }
                @Override public Object read(JsonReader in) throws IOException {
                    if (in.peek() == JsonToken.NULL) {
                        in.nextNull();
                        return null;
                    }
                    return enumFrom(enumClass, in.nextString());
                }
            };
        }
    }

    private static String enumText(Enum<?> e) {
        try {
            Object r = e.getClass().getMethod("toDb").invoke(e);
            if (r != null) {
                return r.toString();
            }
        } catch (ReflectiveOperationException ignored) {
            // fall through to the plain name
        }
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static Object enumFrom(Class<?> type, String text) {
        try {
            Object r = type.getMethod("fromDb", String.class).invoke(null, text);
            if (r != null) {
                return r;
            }
        } catch (ReflectiveOperationException ignored) {
            // fall through to name matching
        }
        for (Object c : type.getEnumConstants()) {
            Enum<?> e = (Enum<?>) c;
            if (e.name().equalsIgnoreCase(text) || enumText(e).equalsIgnoreCase(text)) {
                return e;
            }
        }
        throw new IllegalArgumentException("Invalid value: " + text);
    }

    // ------------------------------------------------------------------ startup

    public static void main(String[] args) throws Exception {
        security.MessageCrypto.key();
        for (Method m : ApiController.class.getDeclaredMethods()) {
            if (Modifier.isPublic(m.getModifiers()) && !Modifier.isStatic(m.getModifiers())
                    && m.getReturnType() == ApiController.ApiResponse.class) {
                METHODS.put(m.getName(), m);
            }
        }
        if (!METHODS.get("login").getParameters()[0].isNamePresent()) {
            throw new IllegalStateException("Compile with the -parameters flag (see pom.xml).");
        }

        SocialGraph graph = new SocialGraph();
        SOCIAL = new SocialNetworkService(graph);
        MESSAGING = new MessagingService();
        GROUPS = new GroupService();
        MODERATION = new ModerationService(graph);

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newFixedThreadPool(16));
        server.createContext("/api/", Main::handleApi);
        server.createContext("/health", ex -> sendText(ex, 200, "ok"));
        server.createContext("/", Main::handleStatic);

        ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cleanup");
            t.setDaemon(true);
            return t;
        });
        cleaner.scheduleAtFixedRate(Main::cleanup, 10, 10, TimeUnit.MINUTES);

        server.start();
        LOG.info("Nexora is listening on port " + port + ", serving files from " + WEB_ROOT);
    }

    private static ApiController newController() {
        return new ApiController(SOCIAL, MESSAGING, GROUPS, MODERATION);
    }

    // ------------------------------------------------------------------ API

    private static void handleApi(HttpExchange ex) throws IOException {
        try {
            String methodType = ex.getRequestMethod();
            if ("OPTIONS".equals(methodType)) {
                if (!sameOrigin(ex)) {
                    sendJson(ex, 403, fail("Forbidden."));
                    return;
                }
                applyCors(ex);
                ex.sendResponseHeaders(204, -1);
                ex.close();
                return;
            }
            if (!"POST".equals(methodType)) {
                sendJson(ex, 405, fail("Use POST."));
                return;
            }
            if (!sameOrigin(ex)) {
                sendJson(ex, 403, fail("Forbidden."));
                return;
            }
            applyCors(ex);
            String name = ex.getRequestURI().getPath().substring("/api/".length());
            if ("upload".equals(name)) {
                sendJson(ex, 200, fail("File upload is not available yet."));
                return;
            }
            String contentType = ex.getRequestHeaders().getFirst("Content-Type");
            if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
                sendJson(ex, 415, fail("Content-Type must be application/json."));
                return;
            }
            Method method = METHODS.get(name);
            if (method == null) {
                sendJson(ex, 200, fail("Not implemented: " + name));
                return;
            }
            JsonObject args = readArgs(ex);
            if (args == null) {
                sendJson(ex, 400, fail("Invalid request."));
                return;
            }

            String ip = clientIp(ex);
            if ("login".equals(name) && tooMany("login:" + ip, 10, 10 * 60_000L)
                    || "register".equals(name) && tooMany("register:" + ip, 10, 3_600_000L)) {
                sendJson(ex, 429, fail("Too many attempts. Please try again later."));
                return;
            }

            Object[] argv;
            try {
                argv = buildArgs(method, args);
            } catch (IllegalArgumentException e) {
                sendJson(ex, 200, fail(e.getMessage()));
                return;
            }

            String sid = requestSessionId(ex);
            Session session = sid == null ? null : liveSession(sid);
            boolean isLogin = "login".equals(name);
            boolean isResume = "resumeSession".equals(name);
            ApiController api = (session != null && !isLogin) ? session.api : newController();

            Object result = invoke(method, api, argv);

            if (isLogin || (isResume && session == null)) {
                if (api.isLoggedIn()) {
                    if (sid != null) {
                        SESSIONS.remove(sid);               // new id on every login
                    }
                    String newSid = HexFormat.of().formatHex(randomBytes(32));
                    SESSIONS.put(newSid, new Session(api));
                    setSessionCookie(ex, newSid, SESSION_TTL_MS / 1000);
                    ex.getResponseHeaders().set(SESSION_HEADER, newSid);
                }
            } else if (session != null && !api.isLoggedIn()) {
                SESSIONS.remove(sid);                       // logout, deactivate or delete account
                setSessionCookie(ex, "", 0);
                ex.getResponseHeaders().set(SESSION_HEADER, "");
            }
            sendJson(ex, 200, result);

        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Unhandled error", e);
            sendJson(ex, 500, fail("Server error. Please try again."));
        }
    }

    private static Object invoke(Method m, ApiController api, Object[] argv) {
        try {
            if (!LOCK.tryLock(30, TimeUnit.SECONDS)) {
                return fail("Server is busy. Please try again.");
            }
            try {
                return m.invoke(api, argv);
            } finally {
                LOCK.unlock();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return fail("Server is busy. Please try again.");
        } catch (InvocationTargetException e) {
            LOG.log(Level.SEVERE, "Unexpected error in " + m.getName(), e.getCause());
            return fail("Server error. Please try again.");
        } catch (IllegalAccessException e) {
            LOG.log(Level.SEVERE, "Cannot call " + m.getName(), e);
            return fail("Server error. Please try again.");
        }
    }

    /** The JSON body holds the method's parameters by name; missing numbers/booleans become 0/false. */
    private static Object[] buildArgs(Method m, JsonObject args) {
        Parameter[] ps = m.getParameters();
        Object[] out = new Object[ps.length];
        for (int i = 0; i < ps.length; i++) {
            try {
                out[i] = convert(args.get(ps[i].getName()), ps[i]);
            } catch (RuntimeException e) {
                if (e instanceof IllegalArgumentException && !(e instanceof NumberFormatException)) {
                    throw e;
                }
                throw new IllegalArgumentException("Invalid value for '" + ps[i].getName() + "'.");
            }
        }
        return out;
    }

    private static Object convert(JsonElement el, Parameter p) {
        Class<?> t = p.getType();
        if (el == null || el.isJsonNull()) {
            if (t == int.class) return 0;
            if (t == long.class) return 0L;
            if (t == boolean.class) return false;
            if (t == double.class) return 0.0;
            return null;
        }
        if (t == int.class || t == Integer.class) return el.getAsInt();
        if (t == long.class || t == Long.class) return el.getAsLong();
        if (t == boolean.class || t == Boolean.class) return el.getAsBoolean();
        if (t == String.class) return el.getAsString();
        if (t.isEnum()) return enumFrom(t, el.getAsString());
        return GSON.fromJson(el, p.getParameterizedType());
    }

    private static JsonObject readArgs(HttpExchange ex) {
        try (InputStream in = ex.getRequestBody()) {
            byte[] data = in.readNBytes(MAX_BODY + 1);
            if (data.length > MAX_BODY) {
                return null;
            }
            String text = new String(data, StandardCharsets.UTF_8).trim();
            if (text.isEmpty()) {
                return new JsonObject();
            }
            JsonElement el = JsonParser.parseString(text);
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static ApiController.ApiResponse<Object> fail(String message) {
        return ApiController.ApiResponse.fail(message);
    }

    // ------------------------------------------------------------------ sessions, cookies, limits

    private static Session liveSession(String sid) {
        Session s = SESSIONS.get(sid);
        if (s == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        if (now - s.last > SESSION_TTL_MS) {
            SESSIONS.remove(sid);
            return null;
        }
        s.last = now;
        return s;
    }

    private static byte[] randomBytes(int n) {
        byte[] b = new byte[n];
        RANDOM.nextBytes(b);
        return b;
    }

    private static String cookie(HttpExchange ex, String name) {
        List<String> headers = ex.getRequestHeaders().get("Cookie");
        if (headers == null) {
            return null;
        }
        for (String h : headers) {
            for (String part : h.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && kv[0].equals(name)) {
                    return kv[1];
                }
            }
        }
        return null;
    }

    private static String requestSessionId(HttpExchange ex) {
        String header = ex.getRequestHeaders().getFirst(SESSION_HEADER);
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        return cookie(ex, SID);
    }

    private static void setSessionCookie(HttpExchange ex, String value, long maxAgeSeconds) {
        boolean https = "https".equalsIgnoreCase(ex.getRequestHeaders().getFirst("X-Forwarded-Proto"));
        boolean crossOriginMobile = isCrossOriginMobile(ex);
        String sameSite = (crossOriginMobile && https) ? "None" : "Lax";
        ex.getResponseHeaders().add("Set-Cookie", SID + "=" + value + "; Path=/; HttpOnly; SameSite=" + sameSite
                + "; Max-Age=" + maxAgeSeconds + (https ? "; Secure" : ""));
    }

    private static void applyCors(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null || !sameOrigin(ex)) {
            return;
        }
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", origin);
        h.set("Vary", "Origin");
        h.set("Access-Control-Allow-Credentials", "true");
        h.set("Access-Control-Allow-Methods", "POST, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type, " + SESSION_HEADER);
        h.set("Access-Control-Expose-Headers", SESSION_HEADER);
    }

    private static boolean isCrossOriginMobile(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) {
            return false;
        }
        String host = ex.getRequestHeaders().getFirst("Host");
        try {
            if (host != null && host.equalsIgnoreCase(URI.create(origin).getAuthority())) {
                return false;
            }
        } catch (Exception ignored) {
            return false;
        }
        return isAllowedMobileOrigin(origin);
    }

    private static boolean isAllowedMobileOrigin(String origin) {
        String normalized = origin.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("capacitor://localhost")
                || normalized.equals("ionic://localhost")
                || normalized.equals("https://localhost")
                || normalized.equals("http://localhost")) {
            return true;
        }
        if (normalized.startsWith("http://localhost:")
                || normalized.startsWith("https://localhost:")
                || normalized.startsWith("http://127.0.0.1:")) {
            return true;
        }
        String extra = System.getenv("CORS_ORIGINS");
        if (extra != null && !extra.isBlank()) {
            for (String item : extra.split(",")) {
                if (normalized.equals(item.trim().toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Blocks other websites from calling the API with the visitor's cookie. */
    private static boolean sameOrigin(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null) {
            return true;
        }
        String host = ex.getRequestHeaders().getFirst("Host");
        try {
            if (host != null && host.equalsIgnoreCase(URI.create(origin).getAuthority())) {
                return true;
            }
        } catch (Exception e) {
            return false;
        }
        return isAllowedMobileOrigin(origin);
    }

    private static String clientIp(HttpExchange ex) {
        String xff = ex.getRequestHeaders().getFirst("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return ex.getRemoteAddress().getAddress().getHostAddress();
    }

    private static boolean tooMany(String key, int max, long windowMs) {
        Deque<Long> q = ATTEMPTS.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            long now = System.currentTimeMillis();
            while (!q.isEmpty() && now - q.peekFirst() > windowMs) {
                q.pollFirst();
            }
            if (q.size() >= max) {
                return true;
            }
            q.addLast(now);
            return false;
        }
    }

    private static void cleanup() {
        long now = System.currentTimeMillis();
        SESSIONS.values().removeIf(s -> now - s.last > SESSION_TTL_MS);
        ATTEMPTS.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                while (!e.getValue().isEmpty() && now - e.getValue().peekFirst() > 3_600_000L) {
                    e.getValue().pollFirst();
                }
                return e.getValue().isEmpty();
            }
        });
    }

    // ------------------------------------------------------------------ static files

    private static void handleStatic(HttpExchange ex) throws IOException {
        try {
            String m = ex.getRequestMethod();
            if (!"GET".equals(m) && !"HEAD".equals(m)) {
                sendText(ex, 405, "Method not allowed");
                return;
            }
            String path = ex.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }
            Path file = WEB_ROOT.resolve(path.substring(1)).normalize();
            if (!file.startsWith(WEB_ROOT) || !Files.isRegularFile(file)) {
                sendText(ex, 404, "Not found");
                return;
            }
            byte[] bytes = Files.readAllBytes(file);
            Headers h = ex.getResponseHeaders();
            h.set("Content-Type", contentType(file.getFileName().toString()));
            h.set("Cache-Control", "no-cache");
            h.set("X-Content-Type-Options", "nosniff");
            h.set("X-Frame-Options", "DENY");
            h.set("Referrer-Policy", "same-origin");
            if ("HEAD".equals(m)) {
                ex.sendResponseHeaders(200, -1);
                ex.close();
                return;
            }
            ex.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Static file error", e);
            sendText(ex, 400, "Bad request");
        }
    }

    private static String contentType(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".html")) return "text/html; charset=utf-8";
        if (n.endsWith(".css")) return "text/css; charset=utf-8";
        if (n.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (n.endsWith(".json")) return "application/json; charset=utf-8";
        if (n.endsWith(".svg")) return "image/svg+xml";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".ico")) return "image/x-icon";
        if (n.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    // ------------------------------------------------------------------ responses

    private static void sendJson(HttpExchange ex, int code, Object body) throws IOException {
        byte[] bytes = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        h.set("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange ex, int code, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}