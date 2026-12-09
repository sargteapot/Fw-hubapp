package nz.co.fordwalls.hub;

import java.net.URI;
import java.security.MessageDigest;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.io.*;

final class Trust {
    private Trust() {}
    static boolean hex(String s) { return s != null && s.matches("[a-f0-9]{64}"); }
    static String sha256(byte[] b) throws Exception { return hexBytes(MessageDigest.getInstance("SHA-256").digest(b)); }
    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) { byte[] b=new byte[65536]; int n; while((n=in.read(b))!=-1) md.update(b,0,n); }
        return hexBytes(md.digest());
    }
    private static String hexBytes(byte[] b) { StringBuilder s=new StringBuilder(); for(byte v:b) s.append(String.format(java.util.Locale.ROOT,"%02x",v&255)); return s.toString(); }
    static boolean secureHost(String url,String... hosts) {
        try { URI u=URI.create(url); if(!"https".equals(u.getScheme()) || u.getUserInfo()!=null || u.getHost()==null || (u.getPort()!=-1 && u.getPort()!=443) || u.getFragment()!=null) return false; for(String h:hosts) if(h.equalsIgnoreCase(u.getHost())) return true; } catch(Exception ignored){} return false;
    }
    static boolean signature(byte[] payload, String encodedSignature, String publicKey) throws Exception {
        if(publicKey.isEmpty()) return false;
        Signature s=Signature.getInstance("SHA256withECDSA");
        s.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey))));
        s.update(payload); return s.verify(Base64.getDecoder().decode(encodedSignature));
    }
    static boolean canInstall(long installed,long offered,boolean current,boolean approved, String hash,String cert) { return current && approved && offered>0 && offered>installed && hex(hash) && hex(cert); }
}
