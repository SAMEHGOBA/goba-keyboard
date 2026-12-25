package com.miftah.keyboard;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * v2.39: what the update check needs out of the GitHub "latest release" JSON, and nothing else.
 *
 * Only three fields are read: the tag, the release body (where the bare `versionCode:` line lives)
 * and the first .apk asset's download URL. Pure Java, so the parsing is tested off-device.
 */
public final class ReleaseInfo {
    public final String tag;
    public final String body;
    public final String assetName;
    public final String assetUrl;

    private ReleaseInfo(String tag, String body, String assetName, String assetUrl) {
        this.tag = tag; this.body = body; this.assetName = assetName; this.assetUrl = assetUrl;
    }

    /** Returns null when the JSON is not a release object we can use. Never throws. */
    @SuppressWarnings("unchecked")
    public static ReleaseInfo parse(String json) {
        try {
            Object root = MiniJson.parse(json);
            if (!(root instanceof Map)) return null;
            Map<String, Object> m = (Map<String, Object>) root;
            String tag = m.get("tag_name") instanceof String ? (String) m.get("tag_name") : null;
            String body = m.get("body") instanceof String ? (String) m.get("body") : null;
            String name = null, url = null;
            Object assets = m.get("assets");
            if (assets instanceof List) {
                for (Object a : (List<Object>) assets) {
                    if (!(a instanceof Map)) continue;
                    Map<String, Object> am = (Map<String, Object>) a;
                    Object n = am.get("name"), u = am.get("browser_download_url");
                    if (n instanceof String && u instanceof String && ((String) n).toLowerCase(Locale.US).endsWith(".apk")) {
                        name = (String) n;
                        url = (String) u;
                        break;
                    }
                }
            }
            return new ReleaseInfo(tag, body, name, url);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The version code the release claims, or null when it does not say it unambiguously. */
    public Integer versionCode() { return ReleaseBody.parse(body); }

    /**
     * The whole decision, in one pure place: the code to offer, or null for every "say nothing"
     * case. Updater.check() calls this after the network, so the rules are tested off-device.
     */
    public static Integer usable(String json, int installedCode) {
        ReleaseInfo info = parse(json);
        if (info == null) return null;
        Integer code = info.versionCode();
        if (code == null) return null;
        if (!ReleaseBody.isNewer(code, installedCode)) return null;
        if (!info.assetUrlOk()) return null;
        return code;
    }

    /** Only an https URL on github is acceptable for the download. */
    public boolean assetUrlOk() {
        if (assetUrl == null) return false;
        String u = assetUrl.toLowerCase(Locale.US);
        return u.startsWith("https://github.com/") || u.startsWith("https://objects.githubusercontent.com/");
    }
}
