package com.sucerry.friends;
import java.util.regex.Pattern;
final class SafeLog {
    private static final Pattern AUTH=Pattern.compile("(?i)\\b(Bearer|Basic)\\s+[^\\s,;\\\"']+");
    private static final Pattern KNOWN=Pattern.compile("(?i)\\b(?:github_pat_|gh[pousr]_|sk-|AIza)[A-Za-z0-9_-]+");
    private static final Pattern QUERY=Pattern.compile("(?i)(https?://[^\\s?#\\\"']+)[?#][^\\s\\\"']*");
    private static final Pattern FIELD=Pattern.compile("(?i)([\\\"']?(?:api[_ -]?key|access[_ -]?token|refresh[_ -]?token|token|password|authorization|cookie|set-cookie|secret)[\\\"']?\\s*[:=]\\s*)(?:\\\"(?:\\\\.|[^\\\"\\\\])*\\\"|'(?:\\\\.|[^'\\\\])*'|[^\\s,;}]+)");
    static String redact(String raw){
        if(raw==null)return "";
        // Very large console payloads may be whole requests or chat bodies. Do not retain them.
        if(raw.length()>4096)return "[긴 로그 생략]";
        String x=AUTH.matcher(raw).replaceAll("$1 [가림]");
        x=KNOWN.matcher(x).replaceAll("[가림]");
        x=QUERY.matcher(x).replaceAll("$1?[가림]");
        x=FIELD.matcher(x).replaceAll("$1[가림]");
        return x.length()>700?x.substring(0,700)+"…":x;
    }
}
