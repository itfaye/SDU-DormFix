package kz.sdu.dormfix.auth;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
public class SduPortalAuthProvider implements AuthProvider {

    private static final String BASE = "https://my.sdu.edu.kz/";
    private static final String UA = "Mozilla/5.0 (DormFix)";
    private static final Duration PENDING_TTL = Duration.ofMinutes(5);

    // сессии, ожидающие код с почты: pendingId -> (http-клиент с cookies, sduId, когда истекает)
    private final Map<String, Pending> pendingSessions = new ConcurrentHashMap<>();

    private record Pending(HttpClient client, String sduId, Instant expiresAt) {}

    @Override
    public LoginOutcome login(String sduId, String password) {
        HttpClient client = newClient();
        try {
            Map<String, String> form = loginForm(client, sduId, password);

            HttpRequest login = HttpRequest.newBuilder(URI.create(BASE + "loginAuth.php"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Referer", BASE)
                    .header("User-Agent", UA)
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(encode(form)))
                    .build();
            HttpResponse<String> resp =
                    client.send(login, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            Document doc = Jsoup.parse(resp.body());

            Optional<SduProfile> profile = parseProfile(doc, sduId);
            if (profile.isPresent()) {
                return new LoginOutcome.Success(profile.get());
            }
            if (looksLikeTwoFactorPage(doc)) {
                String pendingId = UUID.randomUUID().toString();
                pendingSessions.put(pendingId, new Pending(client, sduId, Instant.now().plus(PENDING_TTL)));
                return new LoginOutcome.TwoFactorRequired(pendingId);
            }
            return new LoginOutcome.Failed();
        } catch (IOException e) {
            throw new IllegalStateException("SDU portal unavailable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", e);
        }
    }

    @Override
    public Optional<SduProfile> verifyCode(String pendingId, String code) {
        Pending pending = pendingSessions.get(pendingId);
        if (pending == null || pending.expiresAt().isBefore(Instant.now())) {
            pendingSessions.remove(pendingId);
            return Optional.empty();
        }
        try {
            Map<String, String> form = new LinkedHashMap<>();
            form.put("code", code);
            form.put("LogIn", "");

            HttpRequest verify = HttpRequest.newBuilder(URI.create(BASE + "verification.php"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Referer", BASE)
                    .header("User-Agent", UA)
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(encode(form)))
                    .build();
            // клиент сам пройдёт оба редиректа: verification.php -> loginAuth.php?verified=1 -> index.php?verified=1
            HttpResponse<String> resp =
                    pending.client().send(verify, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            Optional<SduProfile> profile = parseProfile(Jsoup.parse(resp.body()), pending.sduId());
            pendingSessions.remove(pendingId); // код одноразовый, использованную сессию больше не держим
            return profile;
        } catch (IOException e) {
            throw new IllegalStateException("SDU portal unavailable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted", e);
        }
    }

    // убираем просроченные ожидающие сессии, чтобы не копились в памяти
    @Scheduled(fixedRate = 60_000)
    void evictExpired() {
        Instant now = Instant.now();
        pendingSessions.values().removeIf(p -> p.expiresAt().isBefore(now));
    }

    private HttpClient newClient() {
        CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        return HttpClient.newBuilder()
                .cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    private Map<String, String> loginForm(HttpClient client, String sduId, String password)
            throws IOException, InterruptedException {
        HttpRequest getLogin = HttpRequest.newBuilder(URI.create(BASE))
                .header("User-Agent", UA).GET().build();
        HttpResponse<String> loginPage =
                client.send(getLogin, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        Map<String, String> form = new LinkedHashMap<>();
        for (Element in : Jsoup.parse(loginPage.body())
                .select("input[type=hidden], input[name=modstring]")) {
            if (!in.attr("name").isEmpty()) form.put(in.attr("name"), in.attr("value"));
        }
        form.put("username", sduId);
        form.put("password", password);
        form.put("LogIn", "Log in");
        return form;
    }

    private boolean looksLikeTwoFactorPage(Document doc) {
        // страница подтверждения кода содержит форму verification.php
        return !doc.select("form[action*=verification.php]").isEmpty()
                || doc.text().contains("Two factor authentication");
    }

    private Optional<SduProfile> parseProfile(Document doc, String expectedId) {
        String id = field(doc, "Student №");
        String full = field(doc, "Fullname :");
        if (id == null || full == null || !id.equals(expectedId)) return Optional.empty();
        String[] parts = full.trim().split("\\s+", 2);
        return Optional.of(new SduProfile(
                id, parts[0], parts.length > 1 ? parts[1] : "", field(doc, "Status :")));
    }

    private String field(Document doc, String labelStart) {
        for (Element label : doc.select("td.clsTd")) {
            if (label.text().trim().startsWith(labelStart)) {
                Element value = label.nextElementSibling();
                if (value != null) return value.text().trim();
            }
        }
        return null;
    }

    private String encode(Map<String, String> form) {
        return form.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }
}