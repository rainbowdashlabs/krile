/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.auth;

import de.chojo.krile.api.ApiService;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.configuration.elements.Api;
import de.chojo.krile.configuration.elements.DiscordLogin;
import de.chojo.krile.data.DatabaseTest;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.service.OwnerService;
import de.chojo.krile.util.Tokens;
import dev.chojo.aether.discordoauth.access.OAuthScope;
import dev.chojo.aether.discordoauth.service.ADiscordOAuthService;
import dev.chojo.aether.discordoauth.service.DiscordClient;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson3;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static de.chojo.sadu.queries.api.call.Call.call;
import static de.chojo.sadu.queries.api.query.Query.query;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthRoutesTest extends DatabaseTest {
    private static final String FRONTEND = "https://krile.example.com";
    private static final String STATE = "abc";

    private final HttpClient client =
            HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private Javalin discord;
    private Javalin server;
    private Sessions sessions;

    @BeforeEach
    void setUp() {
        query("DELETE FROM web_session").single().delete();
        discord = Javalin.create(config -> {
                    config.jsonMapper(new JavalinJackson3(JsonMapper.builder().build(), false));
                    config.routes.post(
                            "/api/oauth2/token",
                            ctx -> ctx.json(Map.of(
                                    "access_token", "access",
                                    "refresh_token", "refresh",
                                    "expires_in", 604800,
                                    "scope", "identify guilds",
                                    "token_type", "Bearer")));
                    config.routes.get("/api/users/@me", ctx -> ctx.json(Map.of("id", "42", "username", "nora")));
                })
                .start("127.0.0.1", 0);
    }

    private void serve(boolean loginConfigured) {
        serve(loginConfigured, FRONTEND);
    }

    private void serve(boolean loginConfigured, String url) {
        Api api = mock(Api.class);
        DiscordLogin login = mock(DiscordLogin.class);
        when(api.url()).thenReturn(url);
        when(api.discord()).thenReturn(login);
        when(login.enabled(anyString())).thenReturn(loginConfigured);

        sessions = new Sessions(data().sessions());
        DiscordClient discordClient = new DiscordClient(
                new DiscordLogin().oauth("1"), URI.create("http://127.0.0.1:" + discord.port() + "/"));
        KrileLogin krileLogin = new KrileLogin(discordClient, api, sessions);

        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().baseSettings().isOwner(anyLong())).thenReturn(false);
        ShardManager shardManager = mock(ShardManager.class, RETURNS_DEEP_STUBS);
        User user = mock(User.class);
        when(user.getId()).thenReturn("42");
        when(user.getEffectiveName()).thenReturn("Nora");
        when(user.getEffectiveAvatarUrl()).thenReturn("https://cdn.example.com/avatar.png");
        when(shardManager.retrieveUserById(42L).complete()).thenReturn(user);

        AuthRoutes routes = new AuthRoutes(krileLogin, sessions, () -> shardManager, configuration);
        AccessCheck check = new AccessCheck(sessions, mock(GuildAccess.class), mock(OwnerService.class), configuration);
        server = ApiService.create(Set.of(routes), check::check).start("127.0.0.1", 0);
    }

    @AfterEach
    void tearDown() {
        discord.stop();
        if (server != null) server.stop();
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
    }

    private HttpResponse<String> callback(String cookieState) throws IOException, InterruptedException {
        return callback(cookieState, "/manage", null);
    }

    private HttpResponse<String> callback(String cookieState, String path, String session)
            throws IOException, InterruptedException {
        String state = URLEncoder.encode(STATE + "::" + path, StandardCharsets.UTF_8);
        HttpRequest.Builder request = request(AuthRoutes.CALLBACK + "?code=code&state=" + state);
        StringBuilder cookies = new StringBuilder();
        if (cookieState != null)
            cookies.append(ADiscordOAuthService.STATE_COOKIE).append('=').append(cookieState);
        if (session != null) {
            if (!cookies.isEmpty()) cookies.append("; ");
            cookies.append(Sessions.COOKIE).append('=').append(session);
        }
        if (!cookies.isEmpty()) request.header("Cookie", cookies.toString());
        return send(request);
    }

    private static String location(HttpResponse<?> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static void unusedFor(String token, Duration unused) {
        query("""
                        UPDATE web_session
                        SET last_seen = (now() AT TIME ZONE 'UTC') - make_interval(secs => ?)
                        WHERE token_hash = ?""")
                .single(call().bind(unused.toSeconds()).bind(Tokens.hash(token)))
                .update();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"https://evil.example.com", "//evil.example.com", "/\\evil.example.com", "/\t/evil.example.com"})
    void aReturnPathOutsideTheFrontendReturnsToItsRoot(String path) throws IOException, InterruptedException {
        serve(true);

        assertEquals(FRONTEND + "/", location(callback(STATE, path, null)));
    }

    @Test
    void aCallbackWithoutTheStateCookieFails() throws IOException, InterruptedException {
        serve(true);

        HttpResponse<String> response = callback(null, "/manage", null);

        assertEquals(FRONTEND + KrileLogin.FAILED_PATH, location(response));
        assertTrue(sessionCookie(response).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "krile.example.com", "/manage", "ftp://krile.example.com"})
    void loginNeedsAnAbsoluteWebAddress(String url) throws IOException, InterruptedException {
        serve(true, url);

        assertEquals(503, send(request(AuthRoutes.START)).statusCode());
    }

    @Test
    void aNewLoginEndsTheOldSession() throws IOException, InterruptedException {
        serve(true);
        String old = token(sessionCookie(callback(STATE)).orElseThrow());

        String renewed = token(sessionCookie(callback(STATE, "/manage", old)).orElseThrow());

        assertEquals(Optional.empty(), data().sessions().use(old, Duration.ofDays(30)));
        assertTrue(data().sessions().use(renewed, Duration.ofDays(30)).isPresent());
    }

    @Test
    void theCookieIsRenewedWhenItsUseIsRecorded() throws IOException, InterruptedException {
        serve(true);
        String token = token(sessionCookie(callback(STATE)).orElseThrow());
        HttpRequest.Builder me = request(AuthRoutes.ME).header("Cookie", Sessions.COOKIE + "=" + token);

        assertTrue(sessionCookie(send(me)).isEmpty());

        unusedFor(token, Duration.ofMinutes(2));
        String renewed = sessionCookie(send(request(AuthRoutes.ME).header("Cookie", Sessions.COOKIE + "=" + token)))
                .orElseThrow();
        assertEquals(token, token(renewed));
        assertTrue(renewed.contains("Max-Age=" + Sessions.IDLE.toSeconds()), renewed);
    }

    private static Optional<String> sessionCookie(HttpResponse<?> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(cookie -> cookie.startsWith(Sessions.COOKIE + "="))
                .findFirst();
    }

    private static Set<String> scopes(String location) {
        String query = URI.create(location).getRawQuery();
        return Arrays.stream(query.split("&"))
                .filter(parameter -> parameter.startsWith("scope="))
                .flatMap(parameter ->
                        Arrays.stream(parameter.substring("scope=".length()).split("%20")))
                .collect(Collectors.toSet());
    }

    private static String token(String cookie) {
        return cookie.substring(Sessions.COOKIE.length() + 1, cookie.indexOf(';'));
    }

    @Test
    void startRedirectsToDiscord() throws IOException, InterruptedException {
        serve(true);

        HttpResponse<String> response = send(request(AuthRoutes.START + "?state=/manage"));

        assertEquals(302, response.statusCode());
        String location = response.headers().firstValue("Location").orElseThrow();
        assertTrue(location.contains("/oauth2/authorize?"), location);
        assertEquals(Set.of("guilds", "identify"), scopes(location));
    }

    @Test
    void aFinishedLoginSetsTheSessionCookie() throws IOException, InterruptedException {
        serve(true);

        HttpResponse<String> response = callback(STATE);

        assertEquals(
                FRONTEND + "/manage", response.headers().firstValue("Location").orElseThrow());
        String cookie = sessionCookie(response).orElseThrow();
        assertTrue(cookie.contains("Path=/api"), cookie);
        assertTrue(cookie.contains("HttpOnly"), cookie);
        assertTrue(cookie.contains("Secure"), cookie);
        assertTrue(cookie.contains("SameSite=Lax"), cookie);
        WebSession session =
                data().sessions().use(token(cookie), Duration.ofDays(30)).orElseThrow();
        assertEquals(42, session.userId());
        assertEquals(Set.of(OAuthScope.IDENTIFY, OAuthScope.GUILDS), session.scopes());
    }

    @Test
    void aForeignStateReturnsToTheStartPage() throws IOException, InterruptedException {
        serve(true);

        HttpResponse<String> response = callback("other");

        assertEquals(
                FRONTEND + KrileLogin.FAILED_PATH,
                response.headers().firstValue("Location").orElseThrow());
        assertTrue(sessionCookie(response).isEmpty());
    }

    @Test
    void meShowsTheLoggedInUser() throws IOException, InterruptedException {
        serve(true);
        String token = token(sessionCookie(callback(STATE)).orElseThrow());

        HttpResponse<String> response = send(request(AuthRoutes.ME).header("Cookie", Sessions.COOKIE + "=" + token));

        assertEquals(200, response.statusCode());
        assertEquals(
                "{\"id\":\"42\",\"name\":\"Nora\",\"avatarUrl\":\"https://cdn.example.com/avatar.png\",\"botOwner\":false}",
                response.body());
        assertEquals(401, send(request(AuthRoutes.ME)).statusCode());
    }

    @Test
    void logoutEndsTheSession() throws IOException, InterruptedException {
        serve(true);
        String token = token(sessionCookie(callback(STATE)).orElseThrow());

        HttpResponse<String> response = send(request(AuthRoutes.LOGOUT)
                .POST(HttpRequest.BodyPublishers.noBody())
                .header("Cookie", Sessions.COOKIE + "=" + token)
                .header(AccessCheck.CLIENT_HEADER, "web"));

        assertEquals(204, response.statusCode());
        String removed = sessionCookie(response).orElseThrow();
        assertTrue(removed.startsWith(Sessions.COOKIE + "=;"), removed);
        assertTrue(removed.contains("Path=/api"), removed);
        assertEquals(Optional.empty(), data().sessions().use(token, Duration.ofDays(30)));
    }

    @Test
    void loginWithoutADiscordApplicationIsRefused() throws IOException, InterruptedException {
        serve(false);

        HttpResponse<String> response = send(request(AuthRoutes.START));

        assertEquals(503, response.statusCode());
        assertEquals("{\"code\":\"login-disabled\"}", response.body());
    }

    @Test
    void expiringSessionsAreHandedToTheRefresh() throws IOException, InterruptedException {
        serve(true);
        callback(STATE);

        assertEquals(List.of(), loginFor().getExpiringTokens(Instant.now()));
        assertEquals(
                1,
                loginFor()
                        .getExpiringTokens(Instant.now().plus(Duration.ofDays(8)))
                        .size());
    }

    private KrileLogin loginFor() {
        Api api = mock(Api.class);
        when(api.url()).thenReturn(FRONTEND);
        when(api.discord()).thenReturn(new DiscordLogin());
        return new KrileLogin(mock(DiscordClient.class), api, sessions);
    }
}
