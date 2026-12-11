package nz.co.fordwalls.hub;
final class ReleaseChannel {
    static boolean stable(String version, boolean explicitlyStable){
        return explicitlyStable && version!=null && version.matches("[0-9]+(?:\\.[0-9]+){1,3}");
    }
    static boolean allows(boolean includeAlpha,String version,boolean explicitlyStable){
        return includeAlpha || stable(version,explicitlyStable);
    }
    static boolean fleetChannel(String repo,String pkg){
        return "Fw-downloadable".equals(repo)&&"nz.co.fordwalls.fwfleet".equals(pkg);
    }
    static String versionFor(String repo,String pkg,String tag){
        if(tag==null)return null;
        if("Fw-downloadable".equals(repo)){
            if(!fleetChannel(repo,pkg)||!tag.startsWith("fleet-v"))return null;
            String normal=tag.substring("fleet-".length());
            return validTag(normal)?normal.substring(1):null;
        }
        return validTag(tag)?tag.substring(1):null;
    }
    static String sharedVersion(String channel,String tag){
        if(channel==null||!channel.matches("[a-z0-9][a-z0-9-]{0,49}")||java.util.Arrays.asList("collections","driver","dispatch","vault","hub").contains(channel)||tag==null||!tag.startsWith(channel+"-"))return null;
        String normal=tag.substring(channel.length()+1);
        return validTag(normal)?normal.substring(1):null;
    }
    static boolean validTag(String tag){
        return tag!=null&&tag.matches("v[0-9]+(?:\\.[0-9]+){1,3}(?:-[A-Za-z0-9.-]+)?");
    }
}
