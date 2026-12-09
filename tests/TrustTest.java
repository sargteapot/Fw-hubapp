package nz.co.fordwalls.hub;
import java.security.*;
import java.util.Base64;
public class TrustTest {
  static int tests=0;
  static void check(boolean b){if(!b)throw new AssertionError("Check "+(tests+1));tests++;}
  public static void main(String[] args)throws Exception{
    String hex="a".repeat(64);
    check(Trust.hex(hex));check(!Trust.hex("a"));check(!Trust.hex("G".repeat(64)));
    check(Trust.secureHost("https://github.com/a/b/releases/download/x/a.apk","github.com"));
    check(!Trust.secureHost("http://github.com/a","github.com"));check(!Trust.secureHost("https://github.com.evil.test/a","github.com"));check(!Trust.secureHost("https://evil@github.com/a","github.com"));check(!Trust.secureHost("https://github.com:444/a","github.com"));
    check(Trust.canInstall(1,2,true,true,hex,hex));check(!Trust.canInstall(2,2,true,true,hex,hex));check(!Trust.canInstall(2,1,true,true,hex,hex));check(!Trust.canInstall(1,2,false,true,hex,hex));check(!Trust.canInstall(1,2,true,false,hex,hex));check(!Trust.canInstall(1,2,true,true,"",hex));
    KeyPairGenerator g=KeyPairGenerator.getInstance("EC");g.initialize(256);KeyPair k=g.generateKeyPair();Signature s=Signature.getInstance("SHA256withECDSA");s.initSign(k.getPrivate());byte[] p="catalogue".getBytes();s.update(p);String sig=Base64.getEncoder().encodeToString(s.sign()),key=Base64.getEncoder().encodeToString(k.getPublic().getEncoded());check(Trust.signature(p,sig,key));check(!Trust.signature("changed".getBytes(),sig,key));check(!Trust.signature(p,sig,""));
    check(Trust.sha256(new byte[0]).equals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"));
    System.out.println(tests+" trust checks passed");
  }
}
