package com.sucerry.friends;

/** PIN metadata is recorded only after an existing secret was verified or a new one was set. */
final class PinFormat {
    static int numericLength(String value) {
        if(value==null||value.length()<6||value.length()>128)return 0;
        for(int i=0;i<value.length();i++)if(value.charAt(i)<'0'||value.charAt(i)>'9')return 0;
        return value.length();
    }
    static int validLength(int n){return n>=6&&n<=128?n:0;}
    static int migrateMode(int n){return n==0?0:2;}
}
