package nz.co.fordwalls.hub;
final class ReleaseChannel {
    static boolean stable(String version, boolean explicitlyStable){
        return explicitlyStable && version!=null && version.matches("[0-9]+(?:\\.[0-9]+){1,3}");
    }
    static boolean allows(boolean includeAlpha,String version,boolean explicitlyStable){
        return includeAlpha || stable(version,explicitlyStable);
    }
    static boolean validTag(String tag){
        return tag!=null&&tag.matches("v[0-9]+(?:\\.[0-9]+){1,3}(?:-[A-Za-z0-9.-]+)?");
    }
}
