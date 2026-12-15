package io.exignoto.connect;

import java.net.URI;
import java.util.Locale;

/** Conservative offline syntax policy. Not a malicious-site reputation service. */
final class LinkPolicy {
    static final String DEFAULT_URL = "https://example.org/";
    static String validate(String input) {
        if (input == null) throw invalid();
        String s = input.trim();
        if (s.length() == 0 || s.length() > 240) throw invalid();
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            if (c <= 32 || c >= 127 || c == '\\') throw invalid();
        }
        if (!s.contains("://")) s="https://"+s;
        if (s.length()>240 || !s.startsWith("https://")) throw invalid();
        try {
            URI uri=new URI(s);
            String host=uri.getHost();
            if (!"https".equals(uri.getScheme()) || host==null || uri.getRawUserInfo()!=null
                    || uri.getPort()!=-1 || uri.getRawQuery()!=null || uri.getRawFragment()!=null)
                throw invalid();
            host=host.toLowerCase(Locale.ROOT);
            if (host.length()>253 || !host.matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")
                    || !host.matches(".*\\.[a-z]{2,63}") || host.endsWith(".local")
                    || host.endsWith(".internal") || host.endsWith(".localhost")
                    || host.endsWith(".lan") || host.endsWith(".onion") || host.endsWith(".test")
                    || host.endsWith(".invalid") || host.endsWith(".home") || host.endsWith(".arpa"))
                throw invalid();
            for(String label:host.split("\\."))
                if(label.length()>63 || label.startsWith("-") || label.endsWith("-") || label.startsWith("xn--"))
                    throw invalid();
            // Keep the URL visibly identical across all sharing methods; reject encoded controls.
            if(s.matches("(?i).*%(0[0-9a-f]|1[0-9a-f]|7f|5c).*")) throw invalid();
            return "https://"+host+(uri.getRawPath().isEmpty()?"/":uri.getRawPath());
        } catch(java.net.URISyntaxException e) { throw invalid(); }
    }
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Use a public HTTPS domain and optional path, up to 240 characters. No passwords, ports, query strings or fragments.");
    }
}
