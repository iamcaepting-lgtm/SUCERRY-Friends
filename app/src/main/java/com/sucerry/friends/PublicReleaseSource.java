package com.sucerry.friends;

/** Strict owner/repo input; no credentials, query strings, or third-party hosts. */
final class PublicReleaseSource {
    static String normalizeRepo(String v){
        if(v==null)return null;
        v=v.trim();String prefix="https://github.com/";
        if(v.startsWith(prefix))v=v.substring(prefix.length());
        while(v.endsWith("/"))v=v.substring(0,v.length()-1);
        if(!v.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}")||v.endsWith("/.")||v.endsWith("/.."))return null;
        return v;
    }
}
