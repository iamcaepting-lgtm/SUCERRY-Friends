package com.sucerry.friends;

import java.net.URI;
import java.util.Locale;

/** Allow only the local Termux origin or a user-entered, certificate-verified HTTPS origin. */
final class ServerAddress {
    static final String LOCAL="http://127.0.0.1:8000/";
    static String normalize(String value){
        try {
            URI u=new URI(value.trim());
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawQuery()!=null||u.getRawFragment()!=null||u.getPort()==0||u.getPort()>65535||u.getPort() < -1) return null;
            String path=u.getRawPath();if(path!=null&&!path.isEmpty()&&!path.equals("/"))return null;
            return new URI("https",null,u.getHost().toLowerCase(Locale.ROOT),u.getPort()==443?-1:u.getPort(),"/",null,null).toASCIIString();
        }catch(Exception e){return null;}
    }
    static boolean sameOrigin(String base,String value){
        try{
            URI a=new URI(base),b=new URI(value);
            return a.getHost()!=null&&b.getHost()!=null&&b.getRawUserInfo()==null&&a.getScheme().equalsIgnoreCase(b.getScheme())&&a.getHost().equalsIgnoreCase(b.getHost())&&port(a)==port(b);
        }catch(Exception e){return false;}
    }
    private static int port(URI u){return u.getPort()!=-1?u.getPort():"https".equalsIgnoreCase(u.getScheme())?443:80;}
}
