package de.coulees.B1progame.musicxcst.client;

import com.mojang.blaze3d.Blaze3D;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.coulees.B1progame.musicxcst.data.AlbumBook;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.function.Consumer;

/**
 * The album editor in the player's browser. Like the disc art editor it listens on this computer only and
 * answers only to the secret link it opened itself.
 */
public final class AlbumWebEditor {
    private static final String PAGE = "/assets/musicxcst/editor/album.html";

    private static HttpServer server;
    private static String link = "";

    private AlbumWebEditor() {
    }

    public static synchronized void open(String data, Consumer<String> saved) throws IOException {
        serve(data, saved);
        Blaze3D.openUri(URI.create(link));
    }

    /** Starts the server without opening a browser; returns the link. */
    public static synchronized String serve(String data, Consumer<String> saved) throws IOException {
        close();
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        String token = HexFormat.of().formatHex(random);
        // the same address every time, so that the browser remembers the AI settings
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 47616), 0);
        } catch (IOException taken) {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        }
        String[] current = {data};
        server.createContext("/", exchange -> {
            try (exchange) {
                String query = String.valueOf(exchange.getRequestURI().getQuery());
                if (query.startsWith("t=" + token + "&p=") && exchange.getRequestURI().getPath().equals("/picture")
                        && exchange.getRequestMethod().equals("GET")) {
                    String hash = query.substring(query.indexOf("&p=") + 3);
                    if (hash.matches("[0-9a-f]{64}") && Downloads.has(de.coulees.B1progame.musicxcst.net.Packets.ART, hash)) {
                        reply(exchange, 200, "image/png", java.nio.file.Files.readAllBytes(Downloads.path(de.coulees.B1progame.musicxcst.net.Packets.ART, hash)));
                    } else {
                        if (hash.matches("[0-9a-f]{64}")) {
                            Minecraft.getInstance().execute(() -> Downloads.request(de.coulees.B1progame.musicxcst.net.Packets.ART, hash, -1));
                        }
                        reply(exchange, 404, "text/plain", new byte[0]);
                    }
                    return;
                }
                if (query.startsWith("t=" + token + "&u=") && exchange.getRequestURI().getPath().equals("/fetch")
                        && exchange.getRequestMethod().equals("GET")) {
                    try {
                        String raw = exchange.getRequestURI().getRawQuery();
                        byte[] image = fetchImage(URI.create(java.net.URLDecoder.decode(raw.substring(raw.indexOf("&u=") + 3), StandardCharsets.UTF_8)));
                        reply(exchange, 200, "application/octet-stream", image);
                    } catch (Exception failed) {
                        reply(exchange, 502, "text/plain", "That photo could not be loaded.".getBytes(StandardCharsets.UTF_8));
                    }
                    return;
                }
                if (!("t=" + token).equals(query)) {
                    reply(exchange, 403, "text/plain", "Open the editor from the album in the game.".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                switch (exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath()) {
                    case "GET /" -> {
                        try (InputStream page = AlbumWebEditor.class.getResourceAsStream(PAGE)) {
                            reply(exchange, 200, "text/html; charset=utf-8", page.readAllBytes());
                        }
                    }
                    case "GET /data" -> reply(exchange, 200, "application/json", current[0].getBytes(StandardCharsets.UTF_8));
                    case "POST /save" -> {
                        byte[] body = exchange.getRequestBody().readNBytes(AlbumBook.MAX_BYTES + 1);
                        if (body.length > AlbumBook.MAX_BYTES) {
                            reply(exchange, 413, "text/plain", "Too much text for one album.".getBytes(StandardCharsets.UTF_8));
                            return;
                        }
                        String json = new String(body, StandardCharsets.UTF_8);
                        var kept = AlbumBook.read(current[0]);
                        var written = AlbumBook.read(json);
                        for (String key : new String[] {"title", "intro", "theme", "notes", "introColor", "introPattern", "introPicture"}) {
                            if (written.has(key)) {
                                kept.add(key, written.get(key));
                            }
                        }
                        current[0] = kept.toString();
                        reply(exchange, 200, "text/plain", new byte[0]);
                        Minecraft.getInstance().execute(() -> saved.accept(json));
                    }
                    case "POST /picture" -> {
                        byte[] png = exchange.getRequestBody().readNBytes(1_000_001);
                        try {
                            de.coulees.B1progame.musicxcst.core.ArtStore.validate(png);
                            // the upload belongs to the game thread; this request waits for it
                            var sent = java.util.concurrent.CompletableFuture
                                    .supplyAsync(() -> Uploads.picture(png), Minecraft.getInstance()).thenCompose(one -> one);
                            reply(exchange, 200, "text/plain", sent.get(30, java.util.concurrent.TimeUnit.SECONDS).getBytes(StandardCharsets.UTF_8));
                        } catch (Exception failed) {
                            de.coulees.B1progame.musicxcst.Musicxcst.LOGGER.warn("Page picture not sent", failed);
                            reply(exchange, 503, "text/plain", "The picture could not be sent.".getBytes(StandardCharsets.UTF_8));
                        }
                    }
                    default -> reply(exchange, 404, "text/plain", new byte[0]);
                }
            }
        });
        server.start();
        link = "http://127.0.0.1:" + server.getAddress().getPort() + "/?t=" + token;
        return link;
    }

    private static final java.net.http.HttpClient WEB = java.net.http.HttpClient.newBuilder()
            .followRedirects(java.net.http.HttpClient.Redirect.NEVER).connectTimeout(java.time.Duration.ofSeconds(10)).build();

    /** A picture from the open internet: https only, never an address inside this computer or network, at most 8 MB. */
    private static byte[] fetchImage(URI start) throws Exception {
        URI target = start;
        for (int hop = 0; hop < 5; hop++) {
            if (!"https".equalsIgnoreCase(target.getScheme()) || target.getHost() == null) {
                throw new IOException("only https");
            }
            for (InetAddress address : InetAddress.getAllByName(target.getHost())) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                        || address.isSiteLocalAddress() || address.isMulticastAddress()
                        || address.getAddress().length == 16 && (address.getAddress()[0] & 0xFE) == 0xFC) {
                    throw new IOException("not a public address");
                }
            }
            var response = WEB.send(java.net.http.HttpRequest.newBuilder(target).timeout(java.time.Duration.ofSeconds(20))
                    .header("User-Agent", "Mozilla/5.0 (compatible; album-editor)").header("Accept", "image/*").GET().build(),
                    java.net.http.HttpResponse.BodyHandlers.ofInputStream());
            int code = response.statusCode();
            if (code >= 300 && code < 400) {
                String next = response.headers().firstValue("location").orElseThrow(() -> new IOException("no target"));
                response.body().close();
                target = target.resolve(next);
                continue;
            }
            String type = response.headers().firstValue("content-type").orElse("");
            if (code != 200 || !type.startsWith("image/") || type.contains("svg")) {
                response.body().close();
                throw new IOException("not a picture");
            }
            try (InputStream body = response.body()) {
                byte[] bytes = body.readNBytes(8_000_001);
                if (bytes.length > 8_000_000) {
                    throw new IOException("too big");
                }
                return bytes;
            }
        }
        throw new IOException("too many redirects");
    }

    private static void reply(HttpExchange exchange, int code, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(code, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            exchange.getResponseBody().write(body);
        }
    }

    public static synchronized void close() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }
}
