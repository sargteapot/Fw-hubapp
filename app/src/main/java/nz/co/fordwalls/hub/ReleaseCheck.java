package nz.co.fordwalls.hub;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

/** Public release metadata only proposes downloads; the APK's permanent signer,
 * actual package and actual version must still be verified by Installer. */
final class ReleaseCheck {
    static String prefix(JSONObject r) throws Exception {
        String path=new java.net.URI(r.getString("apkUrl")).getPath();
        String asset=path.substring(path.lastIndexOf('/')+1);
        Matcher m=Pattern.compile("([A-Za-z0-9_-]+-)([1-9][0-9]{0,8})\\.apk").matcher(asset);
        if(!m.matches()||Long.parseLong(m.group(2))!=r.getLong("versionCode"))return null;
        return m.group(1);
    }
    static JSONObject check(JSONObject app,JSONObject pinned,JSONObject previous,boolean includeAlpha) throws Exception {
        return scan(app,pinned,previous,includeAlpha,false).optJSONObject(0);
    }
    static JSONArray history(JSONObject app,JSONObject pinned,boolean includeAlpha) throws Exception {
        return scan(app,pinned,null,includeAlpha,true);
    }
    private static JSONArray scan(JSONObject app,JSONObject pinned,JSONObject previous,boolean includeAlpha,boolean historical) throws Exception {
        String repo=Catalogue.releaseRepo(pinned),prefix=prefix(pinned);
        boolean speedometer="Fw-Speedometer".equals(repo)&&"nz.co.fordwalls.speedometer".equals(app.optString("packageName"));
        boolean shared="Fw-downloadable".equals(repo);
        String channel=app.optString("id");
        if(shared){
            String path=new java.net.URI(pinned.getString("apkUrl")).getPath();
            String[] parts=path.split("/");
            String tag=parts[parts.length-2];
            String baseline=ReleaseChannel.sharedVersion(channel,tag);
            if(prefix==null||!prefix.startsWith("FW-")||baseline==null||!baseline.equals(pinned.optString("versionName")))return new JSONArray();
        }
        if(prefix==null&&!speedometer)return new JSONArray();
        String base="https://github.com/sargteapot/"+repo+"/releases/download/";
        JSONArray list=new JSONArray(new String(SelfUpdate.get("https://api.github.com/repos/sargteapot/"+repo+"/releases?per_page="+(historical||shared?100:12),true,historical||shared?4*1024*1024:1024*1024),StandardCharsets.UTF_8));
        long minimum=historical?0:Math.max(includeAlpha?pinned.getLong("versionCode"):0,previous==null?0:previous.getLong("versionCode"));
        java.util.TreeMap<Long,JSONObject> found=new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        for(int i=0;i<list.length();i++){
            JSONObject release=list.getJSONObject(i);String tag=release.optString("tag_name");
            String version=shared?ReleaseChannel.sharedVersion(channel,tag):ReleaseChannel.versionFor(repo,app.optString("packageName"),tag);
            if(release.optBoolean("draft")||version==null||!ReleaseChannel.allows(includeAlpha,version,release.has("prerelease")&&!release.optBoolean("prerelease",true)))continue;
            JSONArray assets=release.optJSONArray("assets");if(assets==null)continue;
            for(int j=0;j<assets.length();j++){
                JSONObject asset=assets.getJSONObject(j);String name=asset.optString("name");
                Matcher match=Pattern.compile(speedometer?Pattern.quote("FW-Speedometer-"+tag+"-code")+"([1-9][0-9]{0,8})\\.apk":Pattern.quote(prefix)+"([1-9][0-9]{0,8})\\.apk").matcher(name);
                if(!match.matches()||!"uploaded".equals(asset.optString("state")))continue;
                long code=Long.parseLong(match.group(1)),size=asset.optLong("size");String url=base+tag+"/"+name;
                if(code<minimum||size<=0||size>250L*1024*1024||!url.equals(asset.optString("browser_download_url")))continue;
                String digest=asset.optString("digest"),hash=digest.startsWith("sha256:")?digest.substring(7):"";
                if(!Trust.hex(hash)){
                    boolean checksum=false;
                    for(int k=0;k<assets.length();k++){JSONObject a=assets.getJSONObject(k);if((name+".sha256").equals(a.optString("name"))&&(url+".sha256").equals(a.optString("browser_download_url"))&&"uploaded".equals(a.optString("state")))checksum=true;}
                    if(!checksum)continue;
                    String[] bits=new String(SelfUpdate.get(url+".sha256",false,4096),StandardCharsets.UTF_8).trim().split("\\s+");
                    if(bits.length!=2||!(bits[1].equals(name)||bits[1].equals("*"+name))||!Trust.hex(bits[0]))continue;hash=bits[0];
                }
                if(code==pinned.getLong("versionCode")&&!hash.equals(pinned.getString("sha256")))throw new SecurityException("Pinned release changed");
                if(previous!=null&&code==previous.getLong("versionCode")&&!hash.equals(previous.getString("sha256")))throw new SecurityException("Release changed without version bump");
                JSONObject existing=found.get(code);if(existing!=null&&!hash.equals(existing.getString("sha256")))throw new SecurityException("Conflicting release version");
                if(existing==null)found.put(code,new JSONObject().put("versionCode",code).put("versionName",version).put("prerelease",release.optBoolean("prerelease",true)).put("apkUrl",url).put("sha256",hash).put("certificateSha256",pinned.getString("certificateSha256")).put("sizeBytes",size).put("minSdk",pinned.optInt("minSdk",26)).put("notes",release.optString("body","").substring(0,Math.min(3000,release.optString("body","").length()))));
            }
        }
        return new JSONArray(found.values());
    }
}
