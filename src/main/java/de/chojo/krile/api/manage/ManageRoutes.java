/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.api.manage;

import com.google.inject.Inject;
import com.google.inject.Provider;
import de.chojo.krile.api.ApiError;
import de.chojo.krile.api.ApiRoutes;
import de.chojo.krile.api.ApiService;
import de.chojo.krile.api.auth.AccessCheck;
import de.chojo.krile.api.auth.GuildAccess;
import de.chojo.krile.api.auth.GuildAccess.AdministratedGuild;
import de.chojo.krile.api.auth.Role;
import de.chojo.krile.api.auth.Sessions;
import de.chojo.krile.configuration.Configuration;
import de.chojo.krile.data.access.GuildData;
import de.chojo.krile.data.access.ManageData;
import de.chojo.krile.data.access.ManageData.GuildRepositoryEntry;
import de.chojo.krile.data.access.ManageData.GuildTag;
import de.chojo.krile.data.access.ManageData.UsedTag;
import de.chojo.krile.data.dao.Identifier;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.WebSession;
import de.chojo.krile.data.dao.tagguild.GuildRepository;
import de.chojo.krile.service.GuildSettingsService;
import de.chojo.krile.service.Refusal;
import de.chojo.krile.service.RefusalCode;
import de.chojo.krile.service.RepositoryService;
import de.chojo.krile.tagimport.ImportStep;
import de.chojo.logutil.marker.LogNotify;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.openapi.HttpMethod;
import io.javalin.openapi.OpenApi;
import io.javalin.openapi.OpenApiContent;
import io.javalin.openapi.OpenApiParam;
import io.javalin.openapi.OpenApiRequestBody;
import io.javalin.openapi.OpenApiRequired;
import io.javalin.openapi.OpenApiResponse;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.attribute.ICategorizableChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.sharding.ShardManager;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.slf4j.LoggerFactory.getLogger;

/**
 * Server management in the web interface: the guilds a user administrates, and for one guild its repositories, their
 * order, the report channel, the tags it uses most and a search over its tags.
 *
 * <p>Every route below {@link #GUILD} is for administrators of that guild ({@link Role#GUILD_ADMIN}). Adding a
 * repository streams its response as one JSON object per line, so the page shows the steps of the import as they happen.
 */
public class ManageRoutes implements ApiRoutes {
    private static final Logger log = getLogger(ManageRoutes.class);

    /**
     * The guilds the user administrates.
     */
    public static final String GUILDS = "/api/v1/guilds";

    /**
     * One guild.
     */
    public static final String GUILD = GUILDS + "/{" + AccessCheck.GUILD_PARAM + "}";

    /**
     * The repositories of a guild.
     */
    public static final String REPOSITORIES = GUILD + "/repositories";

    /**
     * The order of the repositories of a guild.
     */
    public static final String ORDER = REPOSITORIES + "/order";

    /**
     * One repository of a guild.
     */
    public static final String REPOSITORY = REPOSITORIES + "/{repositoryId}";

    /**
     * An update of one repository of a guild.
     */
    public static final String UPDATE = REPOSITORY + "/update";

    /**
     * The channel a guild gets update problems in.
     */
    public static final String REPORT_CHANNEL = GUILD + "/report-channel";

    /**
     * The tags a guild uses most.
     */
    public static final String USAGE = GUILD + "/usage";

    /**
     * The tag names and aliases of a guild.
     */
    public static final String TAGS = GUILD + "/tags";

    private static final int USAGE_SIZE = 25;
    private static final String NDJSON = "application/x-ndjson";

    private final Sessions sessions;
    private final GuildAccess access;
    private final ManageData manage;
    private final GuildData guilds;
    private final RepositoryService repositories;
    private final GuildSettingsService settings;
    private final Configuration configuration;
    private final Provider<ShardManager> shardManager;
    private final JsonMapper json = ApiService.JSON;

    @Inject
    public ManageRoutes(
            Sessions sessions,
            GuildAccess access,
            ManageData manage,
            GuildData guilds,
            RepositoryService repositories,
            GuildSettingsService settings,
            Configuration configuration,
            Provider<ShardManager> shardManager) {
        this.sessions = sessions;
        this.access = access;
        this.manage = manage;
        this.guilds = guilds;
        this.repositories = repositories;
        this.settings = settings;
        this.configuration = configuration;
        this.shardManager = shardManager;
    }

    @Override
    public void register(RoutesConfig routes) {
        routes.get(GUILDS, this::guilds, Role.USER);
        routes.get(GUILD, this::guild, Role.GUILD_ADMIN);
        routes.get(REPOSITORIES, this::repositories, Role.GUILD_ADMIN);
        routes.post(REPOSITORIES, this::add, Role.GUILD_ADMIN);
        routes.put(ORDER, this::order, Role.GUILD_ADMIN);
        routes.delete(REPOSITORY, this::remove, Role.GUILD_ADMIN);
        routes.post(UPDATE, this::update, Role.GUILD_ADMIN);
        routes.put(REPORT_CHANNEL, this::setReportChannel, Role.GUILD_ADMIN);
        routes.delete(REPORT_CHANNEL, this::disableReports, Role.GUILD_ADMIN);
        routes.get(USAGE, this::usage, Role.GUILD_ADMIN);
        routes.get(TAGS, this::tags, Role.GUILD_ADMIN);
    }

    @OpenApi(
            summary = "The guilds the user administrates",
            operationId = "guilds",
            path = GUILDS,
            methods = HttpMethod.GET,
            tags = {"Manage"},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = GuildEntry[].class))})
    private void guilds(Context ctx) {
        WebSession session = sessions.current(ctx).orElseThrow(() -> new Refusal(RefusalCode.UNAUTHORIZED));
        ctx.json(access.administrated(session).stream()
                .map(guild -> GuildEntry.of(guild, guild.krile() ? null : invite(guild.id())))
                .toList());
    }

    @OpenApi(
            summary = "One guild with its channels and report channel",
            operationId = "guild",
            path = GUILD,
            methods = HttpMethod.GET,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = GuildDetail.class)),
                @OpenApiResponse(status = "404")
            })
    private void guild(Context ctx) {
        Guild guild = botGuild(ctx);
        ctx.json(new GuildDetail(
                guild.getId(),
                guild.getName(),
                guild.getIconUrl(),
                settings.reportChannel(guild.getIdLong()).map(String::valueOf).orElse(null),
                channels(guild)));
    }

    @OpenApi(
            summary = "The repositories of a guild, the one with the highest priority first",
            operationId = "guildRepositories",
            path = REPOSITORIES,
            methods = HttpMethod.GET,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = ManagedRepository[].class))})
    private void repositories(Context ctx) {
        int cooldown = configuration.main().repositories().minCheck();
        ctx.json(manage.repositories(botGuild(ctx).getIdLong()).stream()
                .map(entry -> ManagedRepository.of(entry, cooldown))
                .toList());
    }

    @OpenApi(
            summary = "Add a repository to a guild",
            description =
                    "The response holds one JSON object per line: a step of the import ({\"step\": ...}) as it starts, "
                            + "then the added repository ({\"repository\": ...}) or what went wrong ({\"error\": ...}). "
                            + "A source that cannot be read is refused before the first line.",
            operationId = "addGuildRepository",
            path = REPOSITORIES,
            methods = HttpMethod.POST,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = AddRepository.class), required = true),
            responses = {
                @OpenApiResponse(status = "200", content = @OpenApiContent(from = ImportLine.class, type = NDJSON)),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class))
            })
    private void add(Context ctx) throws IOException {
        Guild guild = botGuild(ctx);
        AddRepository body = body(ctx, AddRepository.class);
        Identifier identifier = identifierOf(body.source());
        TagGuild tagGuild = guilds.guild(guild);
        ctx.status(HttpStatus.OK).contentType(NDJSON);
        LineStream out = new LineStream(ctx.res().getOutputStream());
        try {
            var repository = repositories.add(tagGuild, identifier, step -> out.write(ImportLine.step(step)));
            int cooldown = configuration.main().repositories().minCheck();
            ImportLine last = manage.repositories(guild.getIdLong()).stream()
                    .filter(entry -> entry.id() == repository.id())
                    .findFirst()
                    .map(entry -> ImportLine.added(ManagedRepository.of(entry, cooldown)))
                    .orElseGet(() -> ImportLine.failed(ApiError.of(RefusalCode.INTERNAL)));
            out.write(last);
        } catch (Refusal refusal) {
            out.write(ImportLine.failed(ApiError.of(refusal)));
        } catch (RuntimeException e) {
            log.error(LogNotify.NOTIFY_ADMIN, "Adding {} to guild {} failed", identifier, guild.getId(), e);
            out.write(ImportLine.failed(ApiError.of(RefusalCode.INTERNAL)));
        }
    }

    @OpenApi(
            summary = "Put the repositories of a guild into an order",
            operationId = "orderGuildRepositories",
            path = ORDER,
            methods = HttpMethod.PUT,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = RepositoryOrder.class), required = true),
            responses = {@OpenApiResponse(status = "204"), @OpenApiResponse(status = "400")})
    private void order(Context ctx) {
        List<Integer> repositories = body(ctx, RepositoryOrder.class).repositories();
        if (repositories == null || !manage.order(botGuild(ctx).getIdLong(), repositories)) {
            throw new Refusal(RefusalCode.BAD_REQUEST);
        }
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Remove a repository from a guild",
            operationId = "removeGuildRepository",
            path = REPOSITORY,
            methods = HttpMethod.DELETE,
            tags = {"Manage"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true),
                @OpenApiParam(name = "repositoryId", type = Integer.class, required = true)
            },
            responses = {@OpenApiResponse(status = "204"), @OpenApiResponse(status = "404")})
    private void remove(Context ctx) {
        Guild guild = botGuild(ctx);
        repositories.remove(guild, guildRepository(ctx, guild));
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Ask for an update of a repository of a guild",
            operationId = "updateGuildRepository",
            path = UPDATE,
            methods = HttpMethod.POST,
            tags = {"Manage"},
            pathParams = {
                @OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true),
                @OpenApiParam(name = "repositoryId", type = Integer.class, required = true)
            },
            responses = {
                @OpenApiResponse(status = "202"),
                @OpenApiResponse(status = "404"),
                @OpenApiResponse(status = "429", content = @OpenApiContent(from = ApiError.class))
            })
    private void update(Context ctx) {
        repositories.requestUpdate(guildRepository(ctx, botGuild(ctx)));
        ctx.status(HttpStatus.ACCEPTED);
    }

    @OpenApi(
            summary = "Set the channel a guild gets update problems in",
            operationId = "setReportChannel",
            path = REPORT_CHANNEL,
            methods = HttpMethod.PUT,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            requestBody = @OpenApiRequestBody(content = @OpenApiContent(from = ReportChannel.class), required = true),
            responses = {
                @OpenApiResponse(status = "204"),
                @OpenApiResponse(status = "400", content = @OpenApiContent(from = ApiError.class)),
                @OpenApiResponse(status = "404")
            })
    private void setReportChannel(Context ctx) {
        Guild guild = botGuild(ctx);
        GuildMessageChannel channel =
                channelOf(guild, body(ctx, ReportChannel.class).channelId());
        settings.reportChannel(channel);
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "Stop posting update problems in a guild",
            operationId = "disableReports",
            path = REPORT_CHANNEL,
            methods = HttpMethod.DELETE,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            responses = {@OpenApiResponse(status = "204")})
    private void disableReports(Context ctx) {
        settings.disableReports(botGuild(ctx).getIdLong());
        ctx.status(HttpStatus.NO_CONTENT);
    }

    @OpenApi(
            summary = "The tags a guild uses most",
            operationId = "guildUsage",
            path = USAGE,
            methods = HttpMethod.GET,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = UsedTagEntry[].class))})
    private void usage(Context ctx) {
        ctx.json(manage.usage(botGuild(ctx).getIdLong(), USAGE_SIZE).stream()
                .map(UsedTagEntry::of)
                .toList());
    }

    @OpenApi(
            summary = "Search the tag names and aliases of a guild",
            operationId = "guildTags",
            path = TAGS,
            methods = HttpMethod.GET,
            tags = {"Manage"},
            pathParams = {@OpenApiParam(name = AccessCheck.GUILD_PARAM, required = true)},
            queryParams = {@OpenApiParam(name = "search", description = "Part of the name of a tag or alias")},
            responses = {@OpenApiResponse(status = "200", content = @OpenApiContent(from = GuildTagEntry[].class))})
    private void tags(Context ctx) {
        String search = Objects.requireNonNullElse(ctx.queryParam("search"), "");
        ctx.json(manage.tags(botGuild(ctx).getIdLong(), search, ManageData.MAX_ENTRIES).stream()
                .map(GuildTagEntry::of)
                .toList());
    }

    private Identifier identifierOf(@Nullable String source) {
        if (source == null || source.isBlank()) throw new Refusal(RefusalCode.IDENTIFIER_INVALID);
        String value = source.strip();
        if (value.toLowerCase(Locale.ROOT).matches("^[a-z][a-z0-9+.-]*://.*")) {
            return repositories.identifierOfUrl(value);
        }
        return repositories.identifier(value);
    }

    private GuildRepository guildRepository(Context ctx, Guild guild) {
        int id = ctx.pathParamAsClass("repositoryId", Integer.class).get();
        return guilds.guild(guild).repositories().byId(id).orElseThrow(() -> new Refusal(RefusalCode.NOT_FOUND));
    }

    private static GuildMessageChannel channelOf(Guild guild, @Nullable String channelId) {
        GuildMessageChannel channel = guild.getChannelById(GuildMessageChannel.class, snowflake(channelId));
        if (channel == null) throw new Refusal(RefusalCode.NOT_FOUND);
        return channel;
    }

    private static long snowflake(@Nullable String id) {
        if (id == null) throw new Refusal(RefusalCode.BAD_REQUEST);
        try {
            return Long.parseUnsignedLong(id);
        } catch (NumberFormatException e) {
            throw new Refusal(RefusalCode.BAD_REQUEST);
        }
    }

    private Guild botGuild(Context ctx) {
        Guild guild = shardManager.get().getGuildById(guildId(ctx));
        if (guild == null) throw new Refusal(RefusalCode.NOT_FOUND);
        return guild;
    }

    /**
     * The request body as the given type. A body of JSON {@code null} is refused like a malformed one; Javalin's own
     * reading fails on it with an exception that would end as an internal error.
     *
     * @param ctx  the request
     * @param type the type of the body
     * @param <T>  the type of the body
     * @return the body
     */
    private <T> T body(Context ctx, Class<T> type) {
        T body = json.readValue(ctx.body(), type);
        if (body == null) throw new Refusal(RefusalCode.BAD_REQUEST);
        return body;
    }

    private static long guildId(Context ctx) {
        return ctx.pathParamAsClass(AccessCheck.GUILD_PARAM, Long.class).get();
    }

    private @Nullable String invite(String guildId) {
        String invite = configuration.main().links().invite();
        if (invite == null || invite.isBlank()) return null;
        String separator = invite.contains("?") ? "&" : "?";
        return invite + separator + "guild_id=" + guildId + "&disable_guild_select=true";
    }

    /**
     * The lines of a streamed response. Once the client is gone, further lines are dropped, so the import still
     * finishes as it does for the command.
     */
    private final class LineStream {
        private final OutputStream out;
        private boolean closed;

        private LineStream(OutputStream out) {
            this.out = out;
        }

        private void write(ImportLine line) {
            if (closed) return;
            try {
                out.write(json.writeValueAsBytes(line));
                out.write('\n');
                out.flush();
            } catch (IOException e) {
                closed = true;
                log.debug("The client left while adding a repository", e);
            }
        }
    }

    private static List<Channel> channels(Guild guild) {
        List<Channel> channels = new ArrayList<>();
        guild.getCategories()
                .forEach(category -> channels.add(new Channel(category.getId(), category.getName(), "CATEGORY", null)));
        guild.getTextChannels().forEach(channel -> channels.add(channel(channel, "TEXT")));
        guild.getNewsChannels().forEach(channel -> channels.add(channel(channel, "NEWS")));
        return channels;
    }

    private static Channel channel(ICategorizableChannel channel, String kind) {
        return new Channel(channel.getId(), channel.getName(), kind, channel.getParentCategoryId());
    }

    /**
     * A guild the user administrates.
     *
     * @param id      id of the guild
     * @param name    name of the guild
     * @param iconUrl address of its icon, null if it has none
     * @param krile   whether Krile is in the guild, which is needed to manage it
     * @param invite  the address that adds Krile to the guild, null where Krile is in it or no invite is set
     */
    public record GuildEntry(
            @OpenApiRequired String id,
            @OpenApiRequired String name,
            @OpenApiRequired @Nullable String iconUrl,
            boolean krile,
            @OpenApiRequired @Nullable String invite) {
        static GuildEntry of(AdministratedGuild guild, @Nullable String invite) {
            String icon = guild.icon() == null
                    ? null
                    : "https://cdn.discordapp.com/icons/%s/%s.png".formatted(guild.id(), guild.icon());
            return new GuildEntry(guild.id(), guild.name(), icon, guild.krile(), invite);
        }
    }

    /**
     * A guild Krile is in.
     *
     * @param id            id of the guild
     * @param name          name of the guild
     * @param iconUrl       address of its icon, null if it has none
     * @param reportChannel id of the channel update problems go to, null where reports are off
     * @param channels      the categories and the channels Krile could post reports in
     */
    public record GuildDetail(
            @OpenApiRequired String id,
            @OpenApiRequired String name,
            @OpenApiRequired @Nullable String iconUrl,
            @OpenApiRequired @Nullable String reportChannel,
            @OpenApiRequired List<Channel> channels) {}

    /**
     * A channel of a guild, as the channel picker takes it.
     *
     * @param id     id of the channel
     * @param name   name of the channel
     * @param kind   {@code CATEGORY}, {@code TEXT} or {@code NEWS}
     * @param parent id of its category, null if it is in none
     */
    public record Channel(
            @OpenApiRequired String id,
            @OpenApiRequired String name,
            @OpenApiRequired String kind,
            @OpenApiRequired @Nullable String parent) {}

    /**
     * A repository of a guild.
     *
     * @param id         id of the repository
     * @param identifier identifier of the repository
     * @param name       display name, null if the repository sets none
     * @param priority   priority on the guild; the highest serves a tag name first
     * @param tags       number of tags
     * @param checked    when Krile last looked for changes, null before the first import finished
     * @param updated    when its tags last changed, null before the first import finished
     * @param nextUpdate the earliest time an update can be asked for, null when it can be asked for now
     * @param status     what went wrong at the last update, null when it went well
     */
    public record ManagedRepository(
            int id,
            @OpenApiRequired String identifier,
            @OpenApiRequired @Nullable String name,
            int priority,
            int tags,
            @OpenApiRequired @Nullable Instant checked,
            @OpenApiRequired @Nullable Instant updated,
            @OpenApiRequired @Nullable Instant nextUpdate,
            @OpenApiRequired @Nullable String status) {
        static ManagedRepository of(GuildRepositoryEntry entry, int cooldownMinutes) {
            Instant next = entry.checked() == null ? null : entry.checked().plus(cooldownMinutes, ChronoUnit.MINUTES);
            return new ManagedRepository(
                    entry.id(),
                    entry.identifier(),
                    entry.name(),
                    entry.priority(),
                    entry.tags(),
                    entry.checked(),
                    entry.updated(),
                    next != null && next.isAfter(Instant.now()) ? next : null,
                    entry.status());
        }
    }

    /**
     * What to add to a guild.
     *
     * @param source the address of the repository or its identifier
     */
    public record AddRepository(@OpenApiRequired @Nullable String source) {}

    /**
     * One line of the answer to adding a repository; exactly one of its fields is set.
     *
     * @param step       the step of the import that starts
     * @param repository the added repository, on the last line when the import worked
     * @param error      what went wrong, on the last line when it did not
     */
    public record ImportLine(
            @Nullable ImportStep step,
            @Nullable ManagedRepository repository,
            @Nullable ApiError error) {
        static ImportLine step(ImportStep step) {
            return new ImportLine(step, null, null);
        }

        static ImportLine added(ManagedRepository repository) {
            return new ImportLine(null, repository, null);
        }

        static ImportLine failed(ApiError error) {
            return new ImportLine(null, null, error);
        }
    }

    /**
     * An order of the repositories of a guild.
     *
     * @param repositories ids of every repository of the guild, the one with the highest priority first
     */
    public record RepositoryOrder(@OpenApiRequired @Nullable List<Integer> repositories) {}

    /**
     * The channel to post update problems in.
     *
     * @param channelId id of the channel
     */
    public record ReportChannel(@OpenApiRequired @Nullable String channelId) {}

    /**
     * A tag a guild used.
     *
     * @param identifier identifier of its repository
     * @param tagId      id of the tag within the repository
     * @param tag        name of the tag
     * @param views      views on the guild
     */
    public record UsedTagEntry(
            @OpenApiRequired String identifier,
            @OpenApiRequired String tagId,
            @OpenApiRequired String tag,
            long views) {
        static UsedTagEntry of(UsedTag tag) {
            return new UsedTagEntry(tag.identifier(), tag.tagId(), tag.tag(), tag.views());
        }
    }

    /**
     * A tag name or alias of a guild.
     *
     * @param name       the name, the tag's own or one of its aliases
     * @param identifier identifier of the repository of the tag
     * @param tagId      id of the tag within the repository
     * @param tag        name of the tag
     * @param views      views of the tag on the guild
     * @param served     whether {@code /tag} serves this tag for the name; false when a repository of higher
     *                   priority has the same name
     */
    public record GuildTagEntry(
            @OpenApiRequired String name,
            @OpenApiRequired String identifier,
            @OpenApiRequired String tagId,
            @OpenApiRequired String tag,
            long views,
            boolean served) {
        static GuildTagEntry of(GuildTag tag) {
            return new GuildTagEntry(tag.name(), tag.identifier(), tag.tagId(), tag.tag(), tag.views(), tag.served());
        }
    }
}
