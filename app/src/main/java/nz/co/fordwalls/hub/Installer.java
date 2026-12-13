package nz.co.fordwalls.hub;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import java.io.*;
import java.util.UUID;

final class Installer {
    static long version(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static int flags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    static String cert(PackageInfo p) throws Exception {
        android.content.pm.Signature[] signers=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        if(signers==null||signers.length!=1)throw new SecurityException("Unsupported signer count");
        return Trust.sha256(signers[0].toByteArray());
    }
    static PackageInfo installed(Context c,String pkg){try{return c.getPackageManager().getPackageInfo(pkg,flags());}catch(PackageManager.NameNotFoundException e){return null;}}
    static File download(Context c,JSONObject app,JSONObject release,Catalogue catalogue) throws Exception {
        return obtain(c,app,release,catalogue,false);
    }
    // Export only: no installation or uninstall intent is issued here.
    static File archive(Context c,JSONObject app,JSONObject release,Catalogue catalogue) throws Exception {
        return obtain(c,app,release,catalogue,true);
    }
    private static File obtain(Context c,JSONObject app,JSONObject release,Catalogue catalogue,boolean exportOnly) throws Exception {
        String pkg=app.getString("packageName"),status=app.getString("status"),hash=release.getString("sha256"),pin=release.getString("certificateSha256");long code=release.getLong("versionCode"),size=release.getLong("sizeBytes");
        if(release.optInt("minSdk",26)>Build.VERSION.SDK_INT)throw new SecurityException("This release requires a newer Android version");
        if(!catalogue.channelAllows(release))throw new SecurityException("Release channel not enabled");
        boolean self=SelfUpdate.isHub(app);boolean authorised=self?catalogue.selfAuthorised(app,release):catalogue.authorised(app,release);
        PackageInfo old=installed(c,pkg);if(self&&(old==null||!SelfUpdate.PIN.equals(cert(old))))throw new SecurityException("Hub signing identity differs");
        if(exportOnly){
            if(self||!authorised||!catalogue.isApprovedIdentity(app)||code<=0||!Trust.hex(hash)||!Trust.hex(pin)||!(status.equals("public")||status.equals("experimental")))throw new SecurityException("Archive not eligible");
        }else if(!Trust.canInstall(old==null?0:version(old),code,authorised,status.equals("public")||status.equals("experimental"),hash,pin))throw new SecurityException("Release is not eligible");
        if(old!=null&&!cert(old).equals(pin))throw new SecurityException("Installed certificate differs; do not uninstall");
        File dir=new File(c.getCacheDir(),"verified");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache unavailable");File file=new File(dir,UUID.randomUUID()+".apk");
        try{
            URL u=new URL(release.getString("apkUrl"));if(!Trust.secureHost(u.toString(),"github.com","apps.fordwalls.co.nz"))throw new SecurityException("Download origin rejected");
            boolean received=false;for(int hop=0;hop<5;hop++){
                if(!Trust.secureHost(u.toString(),"github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","apps.fordwalls.co.nz"))throw new SecurityException("Redirect rejected");
                HttpsURLConnection conn=(HttpsURLConnection)u.openConnection();conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);conn.setRequestProperty("User-Agent","FW-Hub");conn.setConnectTimeout(20000);conn.setReadTimeout(45000);
                try{int statusCode=conn.getResponseCode();if(statusCode==301||statusCode==302||statusCode==303||statusCode==307||statusCode==308){String location=conn.getHeaderField("Location");if(location==null)throw new IOException("Invalid redirect");u=new URL(u,location);continue;}
                    if(statusCode!=200)throw new IOException("Download unavailable (HTTP "+statusCode+")");long count=0;try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){count+=n;if(count>size)throw new IOException("APK exceeds expected size");out.write(b,0,n);}}if(count!=size)throw new IOException("Incomplete APK");received=true;break;
                }finally{conn.disconnect();}
            }
            if(!received||!hash.equals(Trust.sha256(file)))throw new SecurityException("APK checksum mismatch");
            PackageInfo info=c.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(),flags());
            if(info==null||!pkg.equals(info.packageName)||version(info)!=code||!release.getString("versionName").equals(info.versionName)||!pin.equals(cert(info))||info.applicationInfo==null||info.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT||(info.applicationInfo.flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0)throw new SecurityException("APK identity rejected");
            if(self?!catalogue.selfAuthorised(app,release):!catalogue.authorised(app,release))throw new SecurityException("Catalogue expired during download");return file;
        }catch(Exception e){file.delete();throw e;}
    }
}
