/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.dev;

import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.GuildAccess;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.core.KrileModule;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.demo.DemoService;
import de.chojo.krile.service.OwnerService;
import io.javalin.Javalin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DevRoutesTest {
    private static final long BOT_OWNER = 42L;
    private static final long USER = 7L;
    private final HttpClient client = HttpClient.newHttpClient();
    private final DemoService demo = mock(DemoService.class);
    private Javalin server;

    @AfterEach
    void tearDown() {
        if (server != null) server.stop();
    }

    private void serve(Set<ApiRoutes> areas, Long user) {
        Sessions sessions = mock(Sessions.class);
        if (user == null) {
            when(sessions.current(any())).thenReturn(Optional.empty());
        } else {
            WebSession session = mock(WebSession.class);
            when(session.userId()).thenReturn(user);
            when(sessions.current(any())).thenReturn(Optional.of(session));
        }
        Configuration configuration = mock(Configuration.class, RETURNS_DEEP_STUBS);
        when(configuration.main().baseSettings().isOwner(anyLong())).thenReturn(false);
        when(configuration.main().baseSettings().isOwner(BOT_OWNER)).thenReturn(true);
        AccessCheck check = new AccessCheck(sessions, mock(GuildAccess.class), mock(OwnerService.class), configuration);
        server = ApiService.create(areas, check::check).start("127.0.0.1", 0);
    }

    private int reset() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + DevRoutes.RESET))
                .POST(HttpRequest.BodyPublishers.noBody())
                .header(AccessCheck.CLIENT_HEADER, "web")
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    void aBotOwnerResetsTheDemoData() throws Exception {
        serve(Set.of(new DevRoutes(demo)), BOT_OWNER);

        assertEquals(204, reset());
        verify(demo).seed();
    }

    @Test
    void isHiddenFromEveryoneElse() throws Exception {
        serve(Set.of(new DevRoutes(demo)), USER);

        assertEquals(404, reset());
        verify(demo, never()).seed();
    }

    @Test
    void withoutLoginItIsRefused() throws Exception {
        serve(Set.of(new DevRoutes(demo)), null);

        assertEquals(401, reset());
        verify(demo, never()).seed();
    }

    @Test
    void theRouteOnlyExistsInDemoMode() {
        assertFalse(KrileModule.routes(false).contains(DevRoutes.class));
        assertTrue(KrileModule.routes(true).contains(DevRoutes.class));
    }
}
