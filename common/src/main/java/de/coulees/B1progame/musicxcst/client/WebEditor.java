package de.coulees.B1progame.musicxcst.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.Blaze3D;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.coulees.B1progame.musicxcst.core.ArtStore;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.function.BiConsumer;

/** The disc art editor in the player's browser. It listens on this computer only and needs a secret link. */
public final class WebEditor {
    private static final String PAGE = "/assets/musicxcst/editor/editor.html";

    private static HttpServer server;

    private WebEditor() {
    }

    public static synchronized void open(String name, String color, byte[] art, int style,
                                         BiConsumer<byte[], Integer> finished) throws IOException {
        close();
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        String token = HexFormat.of().formatHex(random);
        JsonObject start = new JsonObject();
        start.addProperty("name", name);
        start.addProperty("color", color);
        start.addProperty("art", art != null);
        start.addProperty("style", style);
        start.addProperty("modern", ClientSettings.modern());

        // the same address every time, so that the browser still has the unfinished drawing
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 47615), 0);
        } catch (IOException taken) {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        }
        server.createContext("/", exchange -> {
            try (exchange) {
                String query = String.valueOf(exchange.getRequestURI().getQuery());
                if (!query.equals("t=" + token) && !query.startsWith("t=" + token + "&")) {
                    reply(exchange, 403, "text/plain", "Open the editor from the CD Writer.".getBytes(StandardCharsets.UTF_8));
                    return;
                }
                switch (exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath()) {
                    case "GET /" -> {
                        try (InputStream page = WebEditor.class.getResourceAsStream(PAGE)) {
                            reply(exchange, 200, "text/html; charset=utf-8", page.readAllBytes());
                        }
                    }
                    case "GET /tex/blueprint_cd.png", "GET /tex/blueprint_cd_label.png", "GET /tex/blueprint_cd_retro.png",
                         "GET /tex/blueprint_cd_retro_label.png" -> {
                        String file = exchange.getRequestURI().getPath().substring("/tex/".length());
                        try (InputStream texture = WebEditor.class.getResourceAsStream("/assets/musicxcst/textures/item/" + file)) {
                            reply(exchange, 200, "image/png", texture.readAllBytes());
                        }
                    }
                    case "GET /art" -> reply(exchange, art == null ? 404 : 200, "image/png", art == null ? new byte[0] : art);
                    case "GET /start" -> reply(exchange, 200, "application/json", start.toString().getBytes(StandardCharsets.UTF_8));
                    case "POST /finish" -> {
                        byte[] png = exchange.getRequestBody().readNBytes(ArtStore.MAX_BYTES + 1);
                        try {
                            ArtStore.validate(png);
                        } catch (IOException exception) {
                            reply(exchange, 400, "text/plain", exception.getMessage().getBytes(StandardCharsets.UTF_8));
                            return;
                        }
                        reply(exchange, 200, "text/plain", new byte[0]);
                        int look = query.endsWith("style=0") ? 0 : query.endsWith("style=1") ? 1 : 2;
                        Minecraft.getInstance().execute(() -> finished.accept(png, look));
                    }
                    default -> reply(exchange, 404, "text/plain", new byte[0]);
                }
            }
        });
        server.start();
        Blaze3D.openUri(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/?t=" + token));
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
