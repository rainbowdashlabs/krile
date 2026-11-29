/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration.elements;

import de.chojo.krile.data.dao.Identifier;
import dev.chojo.aether.common.container.Pair;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record RepositoryLocation(String name, String template, String tld, String filePath, String dirPath) {

    public String url(String user, String repo) {
        return template.replace("{user}", user).replace("{repo}", repo);
    }

    /**
     * Checks whether a URL points to a repository of this location. Besides the clone URL this accepts the address
     * shown in a browser, without the {@code .git} suffix and with a trailing slash, and the SSH clone URL like
     * {@code git@github.com:user/repo.git}.
     *
     * @param url the URL
     * @return true if the URL points to a repository of this location
     */
    public boolean isUrl(String url) {
        return urlPattern().matcher(normalized(url)).matches();
    }

    public Identifier extractIdentifier(String url) {
        Pair<String, String> pair = parseUrl(url);
        return Identifier.of(name, pair.first, pair.second);
    }

    public Pair<String, String> parseUrl(String url) {
        Matcher matcher = urlPattern().matcher(normalized(url));
        if (!matcher.matches()) {
            throw new IllegalArgumentException("%s is not a repository URL of %s".formatted(url, name));
        }
        return Pair.of(matcher.group("user"), matcher.group("repo"));
    }

    private Pattern urlPattern() {
        return Pattern.compile(Pattern.quote(template)
                .replace("{user}", "\\E(?<user>.+?)\\Q")
                .replace("{repo}", "\\E(?<repo>[^/]+?)\\Q"));
    }

    private String normalized(String url) {
        String trimmed = url.strip().replaceAll("/+$", "");
        String ssh = "git@%s:".formatted(URI.create(tld).getHost());
        if (trimmed.startsWith(ssh)) trimmed = tld + "/" + trimmed.substring(ssh.length());
        return trimmed.endsWith(".git") ? trimmed : trimmed + ".git";
    }

    public String filePath(String user, String repo, String branch, String path) {
        return filePath.replace("{user}", user)
                .replace("{repo}", repo)
                .replace("{branch}", branch)
                .replace("{path}", path);
    }

    public String dirPath(String user, String repo, String branch, String path) {
        return dirPath.replace("{user}", user)
                .replace("{repo}", repo)
                .replace("{branch}", branch)
                .replace("{path}", path);
    }

    public String url(Identifier identifier) {
        return url(identifier.user(), identifier.repo());
    }
}
