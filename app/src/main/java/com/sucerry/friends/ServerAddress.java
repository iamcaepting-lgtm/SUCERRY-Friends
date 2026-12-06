package com.sucerry.friends;

import java.net.URI;
import java.util.Locale;

/** Allow HTTPS or literal Tailscale IPv4 HTTP origins. */
final class ServerAddress {
    static final String LOCAL="http://127.0.0.1:8000/";
    static String normalize(String value){
        try {
            URI u=new URI(value.trim());
            String scheme=u.getScheme();
            if((!"https".equalsIgnoreCase(scheme)&&!("http".equalsIgnoreCase(scheme)&&tailnet(u.getHost())))||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||u.getPort()==0||u.getPort()>65535||u.getPort() < -1) return null;
            String path=u.getRawPath();if(path!=null&&!path.isEmpty()&&!path.equals("/"))return null;
            return new URI(scheme.toLowerCase(Locale.ROOT),null,u.getHost().toLowerCase(Locale.ROOT),u.getPort()==("https".equalsIgnoreCase(scheme)?443:80)?-1:u.getPort(),"/",null,null).toASCIIString();
        }catch(Exception e){return null;}
    }
    static boolean tailnet(String host){
        if(host==null||!host.matches("100\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}"))return false;
        String[] parts=host.split("\\.");
        for(String part:parts)if(Integer.parseInt(part)>255||(part.length()>1&&part.startsWith("0")))return false;
        int second=Integer.parseInt(parts[1]);return second>=64&&second<=127;
    }
    static boolean sameOrigin(String base,String value){
        try{
            URI a=new URI(base),b=new URI(value);
            return a.getHost()!=null&&b.getHost()!=null&&b.getRawUserInfo()==null&&a.getScheme().equalsIgnoreCase(b.getScheme())&&a.getHost().equalsIgnoreCase(b.getHost())&&port(a)==port(b);
        }catch(Exception e){return false;}
    }
    private static int port(URI u){return u.getPort()!=-1?u.getPort():"https".equalsIgnoreCase(u.getScheme())?443:80;}
}
