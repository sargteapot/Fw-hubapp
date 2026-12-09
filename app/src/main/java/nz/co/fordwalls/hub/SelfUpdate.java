package nz.co.fordwalls.hub;

import android.content.Context;
import android.content.pm.PackageInfo;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

final class SelfUpdate {
    static final String PKG="nz.co.fordwalls.hub";
    static final String PIN="ecced7c2f0a95939ebb919cd87403dafed2fed91d59f3cf179f0acc9a174e8c2";
    static final String BASE="https://github.com/sargteapot/Fw-hubapp/releases/download/";
    static boolean isHub(JSONObject app){return PKG.equals(app.optString("packageName"));}
    static JSONObject app() throws JSONException {
        return new JSONObject().put("id","hub").put("name","FW Hub").put("packageName",PKG).put("status","experimental").put("releases",new JSONArray());
    }
    static byte[] get(String url,boolean api,int max) throws Exception {
        URL u=new URL(url);
        for(int hop=0;hop<5;hop++){
            if(api?!Trust.secureHost(u.toString(),"api.github.com"):!Trust.secureHost(u.toString(),"github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"))throw new SecurityException("Self-update origin rejected");
            HttpsURLConnection c=(HttpsURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");c.setConnectTimeout(12000);c.setReadTimeout(12000);c.setRequestProperty("User-Agent","FW-Hub");
            if(api)c.setRequestProperty("Accept","application/vnd.github+json");
            try{int code=c.getResponseCode();if(!api&&(code==301||code==302||code==303||code==307||code==308)){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Missing redirect");u=new URL(u,loc);continue;}if(code!=200)throw new IOException("Release check unavailable (HTTP "+code+")");try(InputStream in=c.getInputStream()){return Catalogue.read(in,max);}}finally{c.disconnect();}
        }throw new IOException("Too many redirects");
    }
    static JSONObject check(Context c,boolean includeAlpha) throws Exception {
        PackageInfo installed=Installer.installed(c,PKG);
        if(installed==null||!PIN.equals(Installer.cert(installed)))throw new SecurityException("Hub is not permanently signed");
        JSONArray releases=new JSONArray(new String(get("https://api.github.com/repos/sargteapot/Fw-hubapp/releases?per_page=30",true,1024*1024),StandardCharsets.UTF_8));
        JSONObject best=null;long bestCode=Installer.version(installed);
        for(int i=0;i<releases.length();i++){
            JSONObject r=releases.getJSONObject(i);String tag=r.optString("tag_name");
            if(r.optBoolean("draft")||!ReleaseChannel.validTag(tag)||!ReleaseChannel.allows(includeAlpha,tag.substring(1),r.has("prerelease")&&!r.optBoolean("prerelease",true)))continue;
            JSONArray assets=r.optJSONArray("assets");if(assets==null)continue;
            for(int j=0;j<assets.length();j++){JSONObject a=assets.getJSONObject(j);String name=a.optString("name");
                if(!name.matches("FW-Hub-[1-9][0-9]{0,8}\\.apk")||!"uploaded".equals(a.optString("state")))continue;
                long code=Long.parseLong(name.substring(7,name.length()-4)),size=a.optLong("size");
                String url=BASE+tag+"/"+name;
                if(code<=bestCode||size<=0||size>250L*1024*1024||!url.equals(a.optString("browser_download_url")))continue;
                String digest=a.optString("digest"),hash=digest.startsWith("sha256:")?digest.substring(7):"";
                if(!Trust.hex(hash)){
                    boolean checksum=false;for(int k=0;k<assets.length();k++){JSONObject h=assets.getJSONObject(k);if((name+".sha256").equals(h.optString("name"))&&(url+".sha256").equals(h.optString("browser_download_url"))&&"uploaded".equals(h.optString("state")))checksum=true;}
                    if(!checksum)continue;
                    String line=new String(get(url+".sha256",false,4096),StandardCharsets.UTF_8).trim();
                    String[] bits=line.split("\\s+");if(bits.length!=2||!(bits[1].equals(name)||bits[1].equals("*"+name))||!Trust.hex(bits[0]))continue;hash=bits[0];
                }
                best=new JSONObject().put("versionCode",code).put("versionName",tag.substring(1)).put("prerelease",r.optBoolean("prerelease",true)).put("apkUrl",url).put("sha256",hash).put("certificateSha256",PIN).put("sizeBytes",size).put("minSdk",26).put("notes",r.optString("body",""));bestCode=code;
            }
        }return best;
    }
    static boolean eligible(JSONObject a,JSONObject r){
        if(!isHub(a)||!PIN.equals(r.optString("certificateSha256"))||!Trust.hex(r.optString("sha256")))return false;
        String version=r.optString("versionName");
        return ReleaseChannel.validTag("v"+version)&&
          (BASE+"v"+version+"/FW-Hub-"+r.optLong("versionCode")+".apk").equals(r.optString("apkUrl"));
    }
}
