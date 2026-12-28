/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.commands.tag;

import de.chojo.krile.commands.Replies;
import de.chojo.krile.commands.pagination.Pages;
import de.chojo.krile.commands.pagination.Pagination;
import de.chojo.krile.commands.pagination.Steps;
import de.chojo.krile.data.base.BaseTag;
import de.chojo.krile.data.dao.TagGuild;
import de.chojo.krile.data.dao.repository.tags.Tag;
import de.chojo.krile.data.dao.repository.tags.tag.TagRelated.RelatedTag;
import de.chojo.krile.data.dao.repository.tags.tag.meta.CardMeta;
import de.chojo.krile.data.dao.repository.tags.tag.meta.TagType;
import de.chojo.krile.tagimport.tag.RawTag;
import de.chojo.krile.tagimport.tag.parsing.ComponentsContent;
import io.github.kaktushose.jdac.dispatching.events.ReplyableEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.CommandEvent;
import io.github.kaktushose.jdac.dispatching.events.interactions.ComponentEvent;
import io.github.kaktushose.jdac.dispatching.reply.Component;
import io.github.kaktushose.jdac.dispatching.reply.SendableReply;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.MessageTopLevelComponent;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static io.github.kaktushose.jdac.message.placeholder.Entry.entry;
import static net.dv8tion.jda.api.entities.emoji.Emoji.fromUnicode;

/**
 * Replies with the content of a tag, paged when the tag has several pages.
 * <p>
 * The info and delete buttons use plain custom ids ({@code tag_info:<tag id>}, {@code delete:<user id>}) that
 * {@link de.chojo.krile.service.TagInteractionListener} handles, so they keep working after a restart.
 */
public final class TagMessages {
    private TagMessages() {}

    /**
     * Shows a stored tag publicly, with its info button and, in a guild channel the bot can see, a delete button
     * for the user who called it.
     *
     * @param event event to reply to
     * @param tag   tag to show
     */
    public static void show(ReplyableEvent<?> event, Tag tag) {
        List<Button> buttons = new ArrayList<>();
        if (canDelete(event)) buttons.add(deleteButton(event.getUser()));
        buttons.add(infoButton(tag));
        show(event, tag, buttons, false, relatedMenu(tag));
    }

    /**
     * Shows a tag a command looked up and counts its use, or replies that it doesn't exist and deletes that reply after
     * a minute.
     *
     * @param event event to reply to, already deferred
     * @param guild guild the tag was looked up in
     * @param tag   tag to show, empty if it doesn't exist
     */
    public static void showFound(CommandEvent event, TagGuild guild, Optional<Tag> tag) {
        if (tag.isEmpty()) {
            event.reply("error-tag-notfound");
            event.jdaEvent().getHook().deleteOriginal().queueAfter(1, TimeUnit.MINUTES);
            return;
        }
        guild.tags().used(tag.get());
        show(event, tag.get());
    }

    /**
     * Shows a stored tag only to the user, with its info button and related tags but without a delete button.
     *
     * @param event event to reply to
     * @param tag   tag to show
     */
    public static void showPrivately(ReplyableEvent<?> event, Tag tag) {
        show(event, tag, List.of(infoButton(tag)), true, relatedMenu(tag));
    }

    static Optional<Component<?, ?, ?, ?>> relatedMenu(Tag tag) {
        List<RelatedTag> related = tag.meta().related().all();
        if (related.isEmpty()) return Optional.empty();
        return Optional.of(RelatedTagMenu.menu(related));
    }

    /**
     * Shows a tag.
     *
     * @param event     event to reply to
     * @param tag       tag to show
     * @param buttons   buttons below the tag, may be empty
     * @param ephemeral whether only the user sees the tag
     */
    public static void show(ReplyableEvent<?> event, BaseTag<?> tag, List<Button> buttons, boolean ephemeral) {
        show(event, tag, buttons, ephemeral, Optional.empty());
    }

    private static void show(
            ReplyableEvent<?> event,
            BaseTag<?> tag,
            List<Button> buttons,
            boolean ephemeral,
            Optional<Component<?, ?, ?, ?>> menu) {
        if (tag.meta().tagMeta().type() == TagType.COMPONENTS) {
            showComponents(event, tag, buttons, ephemeral, menu);
            return;
        }
        if (tag.meta().tagMeta().type() == TagType.TEXT
                && tag.meta().tagMeta().card().isCard()) {
            showCard(event, tag, buttons, ephemeral, menu);
            return;
        }
        if (tag.isPaged()) {
            Pages pages = Pages.ofElements(tag.paged(), (text, builder, texts) -> page(tag, text, builder))
                    .ownedBy(event.getUser().getIdLong());
            Pagination.reply(event, pages, ephemeral, buttons, menu);
            return;
        }
        MessageCreateBuilder builder = new MessageCreateBuilder().setAllowedMentions(Collections.emptyList());
        switch (tag.meta().tagMeta().type()) {
            case TEXT -> page(tag, tag.text(), builder);
            case EMBED -> {
                if (!tag.text().isBlank()) builder.setContent(tag.text());
                builder.setEmbeds(tag.embeds());
            }
        }
        if (!buttons.isEmpty()) builder.addComponents(ActionRow.of(buttons));
        SendableReply reply =
                Replies.newMessage(event).ephemeral(ephemeral).builder(message -> message.applyData(builder.build()));
        if (menu.isPresent()) reply = reply.components(menu.get());
        reply.reply();
    }

    /**
     * Shows a Components V2 tag. Its components are sent as they are, without the message resolution of replies, so
     * placeholders, message keys and emoji names in the text of a tag stay text; only the menu of related tags, which
     * holds a message key, is resolved.
     */
    private static void showComponents(
            ReplyableEvent<?> event,
            BaseTag<?> tag,
            List<Button> buttons,
            boolean ephemeral,
            Optional<Component<?, ?, ?, ?>> menu) {
        List<MessageTopLevelComponent> components;
        try {
            components = components(tag, buttons, menu.isPresent());
        } catch (ComponentsContent.InvalidComponents e) {
            Replies.newMessage(event).ephemeral(true).reply("error-repository-parsing", entry("error", e.getMessage()));
            return;
        }
        SendableReply reply = Replies.newMessage(event)
                .ephemeral(ephemeral)
                .allowedMentions(Collections.emptyList())
                .builder(message -> message.useComponentsV2().setComponents(components));
        if (menu.isPresent()) reply = reply.components(menu.get());
        reply.reply();
    }

    /**
     * Shows a text tag as a card, paged when it has more than one page, or step by step when its pages are steps.
     * The tag's buttons go inside the card; the paging or step buttons and the menu of related tags follow below it.
     */
    private static void showCard(
            ReplyableEvent<?> event,
            BaseTag<?> tag,
            List<Button> buttons,
            boolean ephemeral,
            Optional<Component<?, ?, ?, ?>> menu) {
        CardMeta look = tag.meta().tagMeta().card();
        String repository =
                tag instanceof Tag stored ? stored.repository().identifier().toString() : "";
        List<String> pages = tag.paged();
        if (!tag.variants().isEmpty()) {
            int shown = RawTag.defaultVariant(tag.variants(), look);
            SendableReply reply = Replies.newMessage(event)
                    .ephemeral(ephemeral)
                    .builder(message -> variantCard(message, tag, shown, buttons));
            if (tag instanceof Tag stored) reply = reply.components(VariantMenu.menu(stored, shown));
            if (menu.isPresent()) reply = reply.components(menu.get());
            reply.reply();
            return;
        }
        if (look.steps() && pages.size() > 1) {
            Pages steps = Pages.of(
                            pages.size(),
                            (page, builder, texts) -> builder.useComponentsV2()
                                    .setAllowedMentions(Collections.emptyList())
                                    .setComponents(TagCard.card(
                                            pages.get(page),
                                            look,
                                            page,
                                            TagCard.stepFooter(
                                                    page,
                                                    pages.size(),
                                                    texts.get(
                                                            "command-tag-step",
                                                            entry("step", page + 1),
                                                            entry("count", pages.size())),
                                                    pages.get(page),
                                                    repository),
                                            buttons)))
                    .ownedBy(event.getUser().getIdLong());
            Steps.reply(event, steps, ephemeral, menu);
            return;
        }
        if (pages.size() > 1) {
            Pages paged = Pages.of(
                            pages.size(),
                            (page, builder, texts) -> builder.useComponentsV2()
                                    .setAllowedMentions(Collections.emptyList())
                                    .setComponents(TagCard.card(
                                            pages.get(page), look, page, TagCard.footer(repository), buttons)))
                    .ownedBy(event.getUser().getIdLong());
            Pagination.reply(event, paged, ephemeral, List.of(), menu);
            return;
        }
        Container card = TagCard.card(pages.get(0), look, 0, TagCard.footer(repository), buttons);
        SendableReply reply = Replies.newMessage(event)
                .ephemeral(ephemeral)
                .allowedMentions(Collections.emptyList())
                .builder(message -> message.useComponentsV2().setComponents(card));
        if (menu.isPresent()) reply = reply.components(menu.get());
        reply.reply();
    }

    /**
     * The components of a Components V2 tag as Krile sends them: the tag's own, then the buttons in a row. The menu of
     * related tags follows in a row of its own.
     *
     * @param tag     the tag
     * @param buttons the buttons below the tag, may be empty
     * @param related whether the menu of related tags follows
     * @return the top-level components, without the menu
     * @throws ComponentsContent.InvalidComponents if the content can no longer be read, which the import refuses
     */
    static List<MessageTopLevelComponent> components(BaseTag<?> tag, List<Button> buttons, boolean related)
            throws ComponentsContent.InvalidComponents {
        List<MessageTopLevelComponent> components =
                new ArrayList<>(ComponentsContent.parse(tag.paged().get(0), related));
        if (!buttons.isEmpty()) components.add(ActionRow.of(buttons));
        return components;
    }

    /**
     * Switches a message that shows a tag to another of its variants, keeping the buttons it has.
     *
     * @param event   the choice in the menu of the variants, made by the user who called the tag
     * @param tag     the tag
     * @param variant the position of the variant to show
     */
    static void switchVariant(ComponentEvent event, Tag tag, int variant) {
        List<Button> buttons = event.jdaEvent().getMessage().getComponentTree().findAll(Button.class).stream()
                .filter(button -> button.getCustomId() != null)
                .filter(button -> button.getCustomId().startsWith("delete:")
                        || button.getCustomId().startsWith("tag_info:"))
                .toList();
        SendableReply reply = event.with()
                .keepComponents(false)
                .builder(message -> variantCard(message, tag, variant, buttons))
                .components(VariantMenu.menu(tag, variant));
        Optional<Component<?, ?, ?, ?>> related = relatedMenu(tag);
        if (related.isPresent()) reply = reply.components(related.get());
        reply.reply();
    }

    /**
     * Shows a variant of a tag only to the user who chose it, with the menu to switch further.
     *
     * @param event   the choice in the menu of the variants, made by someone who did not call the tag
     * @param tag     the tag
     * @param variant the position of the variant to show
     */
    static void showVariantPrivately(ComponentEvent event, Tag tag, int variant) {
        SendableReply reply = Replies.newMessage(event)
                .ephemeral(true)
                .builder(message -> variantCard(message, tag, variant, List.of(infoButton(tag))))
                .components(VariantMenu.menu(tag, variant));
        Optional<Component<?, ?, ?, ?>> related = relatedMenu(tag);
        if (related.isPresent()) reply = reply.components(related.get());
        reply.reply();
    }

    private static void variantCard(MessageCreateBuilder message, BaseTag<?> tag, int variant, List<Button> buttons) {
        String repository =
                tag instanceof Tag stored ? stored.repository().identifier().toString() : "";
        String intro = tag.paged().isEmpty() ? "" : tag.paged().getFirst();
        message.useComponentsV2()
                .setAllowedMentions(Collections.emptyList())
                .setComponents(TagCard.card(
                        tag.variants().get(variant).shown(intro),
                        tag.meta().tagMeta().card(),
                        0,
                        TagCard.footer(repository),
                        buttons));
    }

    private static void page(BaseTag<?> tag, String text, MessageCreateBuilder builder) {
        builder.setContent(text).setAllowedMentions(Collections.emptyList());
        Optional.ofNullable(tag.meta().tagMeta().image())
                .ifPresent(image ->
                        builder.setEmbeds(new EmbedBuilder().setImage(image).build()));
    }

    private static boolean canDelete(ReplyableEvent<?> event) {
        Guild guild = event.getGuild();
        if (guild == null) return false;
        return guild.getSelfMember().hasPermission(event.jdaEvent().getGuildChannel(), Permission.VIEW_CHANNEL);
    }

    private static Button deleteButton(User user) {
        return Button.secondary("delete:" + user.getId(), fromUnicode("🗑️"));
    }

    private static Button infoButton(Tag tag) {
        return Button.secondary("tag_info:" + tag.id(), fromUnicode("❔"));
    }
}
