package nz.co.fordwalls.hub;
final class UpdatePolicy {
    static boolean needsDirect(boolean noSignedKey){return noSignedKey;}
    static boolean candidate(long installed,long offered,int sdk,int minimum,boolean channelAllowed){return offered>installed&&minimum>0&&sdk>=minimum&&channelAllowed;}
}
