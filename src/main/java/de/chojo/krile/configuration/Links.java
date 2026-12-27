/*
 *     SPDX-License-Identifier: AGPL-3.0-only
 *
 *     Copyright (C) RainbowDashLabs and Contributor
 */

package de.chojo.krile.configuration;

@SuppressWarnings({"FieldMayBeFinal", "FieldCanBeLocal", "CanBeFinal"})
public class Links {
    private String tos = "https://docs.chojo.dev/krile/tos";
    private String invite =
            "https://discord.com/oauth2/authorize?client_id=1126568385732419615&scope=bot&permissions=274877959168";
    private String support = "";
    private String website = "https://docs.chojo.dev/krile";
    private String faq = "https://docs.chojo.dev/krile";
    private String privacy = "https://docs.chojo.dev/krile/privacy";

    public String tos() {
        return tos;
    }

    public String invite() {
        return invite;
    }

    public String support() {
        return support;
    }

    public String website() {
        return website;
    }

    public String faq() {
        return faq;
    }

    public String privacy() {
        return privacy;
    }
}
