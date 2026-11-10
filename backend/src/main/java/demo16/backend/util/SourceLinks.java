package demo16.backend.util;

import java.net.URI;

public final class SourceLinks {
    private SourceLinks() { }

    public static String safeHttp(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            URI uri = URI.create(value.trim());
            if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null) return uri.toASCIIString();
        } catch (IllegalArgumentException ignored) { }
        return null;
    }
}
