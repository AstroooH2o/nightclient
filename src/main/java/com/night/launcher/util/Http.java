package com.night.launcher.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.List;
import java.util.Map;

public final class Http {
    public interface Progress {
        void onProgress(long done, long total, String name);
    }

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public static final String USER_AGENT = "NightLauncher/1.0 (github.com/night-launcher)";

    private Http() {
    }

    private static HttpRequest.Builder get(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", USER_AGENT)
                .GET();
    }

    public static String getString(String url) throws IOException {
        try {
            HttpResponse<byte[]> r = CLIENT.send(get(url).build(), HttpResponse.BodyHandlers.ofByteArray());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode() + " da " + url);
            return new String(r.body(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrotto", e);
        }
    }

    public static JsonElement getJson(String url) throws IOException {
        return JsonParser.parseString(getString(url));
    }

    public static String post(String url, String body, String contentType, Map<String, String> headers) throws IOException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        headers.forEach(b::header);
        try {
            HttpResponse<String> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode() + " da " + url + ": " + r.body());
            return r.body();
        } catch (IOException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrotto", e);
        }
    }

    public static String postJson(String url, String body, Map<String, String> headers) throws IOException {
        return post(url, body, "application/json", headers);
    }

    public static String postForm(String url, Map<String, String> form) throws IOException {
        StringBuilder sb = new StringBuilder();
        form.forEach((k, v) -> {
            if (sb.length() > 0) sb.append('&');
            sb.append(java.net.URLEncoder.encode(k, StandardCharsets.UTF_8))
              .append('=')
              .append(java.net.URLEncoder.encode(v, StandardCharsets.UTF_8));
        });
        return post(url, sb.toString(), "application/x-www-form-urlencoded", Map.of());
    }

    public static void download(String url, Path target, Progress progress) throws IOException {
        try {
            HttpRequest req = get(url).build();
            HttpResponse<InputStream> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode() + " da " + url);
            long total = r.headers().firstValueAsLong("content-length").orElse(-1);
            Path tmp = target.resolveSibling(target.getFileName() + ".download");
            Files.createDirectories(target.getParent());
            long done = 0;
            String name = target.getFileName().toString();
            try (InputStream in = r.body()) {
                try (var out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        if (progress != null) progress.onProgress(done, total, name);
                    }
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrotto", e);
        }
    }

    public static String multipart(String url, Map<String, String> headers, String fileField, Path file,
                                   Map<String, String> fields, Map<String, List<String>> responseHeaders) throws IOException {
        String boundary = "----NightLauncher" + System.nanoTime();
        var byteOut = new java.io.ByteArrayOutputStream();
        var out = new java.io.DataOutputStream(byteOut);
        fields.forEach((k, v) -> {
            try {
                out.writeBytes("--" + boundary + "\r\n");
                out.writeBytes("Content-Disposition: form-data; name=\"" + k + "\"\r\n\r\n");
                out.writeBytes(v + "\r\n");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        try {
            out.writeBytes("--" + boundary + "\r\n");
            out.writeBytes("Content-Disposition: form-data; name=\"" + fileField + "\"; filename=\"" + file.getFileName() + "\"\r\n");
            out.writeBytes("Content-Type: image/png\r\n\r\n");
            out.write(Files.readAllBytes(file));
            out.writeBytes("\r\n--" + boundary + "--\r\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("User-Agent", USER_AGENT)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(byteOut.toByteArray()));
        headers.forEach(b::header);
        try {
            HttpResponse<byte[]> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
            if (responseHeaders != null) responseHeaders.putAll(r.headers().map());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode() + " da " + url + ": " + new String(r.body(), StandardCharsets.UTF_8));
            return new String(r.body(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrotto", e);
        }
    }

    public static class UncheckedIOException extends RuntimeException {
        public UncheckedIOException(IOException cause) {
            super(cause);
        }
    }
}
