package nz.co.fordwalls.hub;
public class ReleaseChannelTest {
 public static void main(String[] args){
  if(!ReleaseChannel.allows(false,"1.8",true))throw new AssertionError("stable");
  for(String v:new String[]{"0.4.3-alpha","1.2-beta","2.0-rc.1","1.2-preview"})
   if(ReleaseChannel.allows(false,v,true)||!ReleaseChannel.allows(true,v,false))throw new AssertionError(v);
  if(ReleaseChannel.allows(false,"2.0",false))throw new AssertionError("prerelease metadata");
  if(!ReleaseChannel.validTag("v2.0")||!ReleaseChannel.validTag("v0.4.3-alpha")||ReleaseChannel.validTag("v1/evil"))throw new AssertionError("tag");
  System.out.println("Stable and preview channel tests passed");
 }
}
