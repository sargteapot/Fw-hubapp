package nz.co.fordwalls.hub;
public class ReleaseChannelTest {
 public static void main(String[] args){
  if(!ReleaseChannel.allows(false,"1.8",true))throw new AssertionError("stable");
  for(String v:new String[]{"0.4.3-alpha","1.2-beta","2.0-rc.1","1.2-preview"})
   if(ReleaseChannel.allows(false,v,true)||!ReleaseChannel.allows(true,v,false))throw new AssertionError(v);
  if(ReleaseChannel.allows(false,"2.0",false))throw new AssertionError("prerelease metadata");
  if(!ReleaseChannel.validTag("v2.0")||!ReleaseChannel.validTag("v0.4.3-alpha")||ReleaseChannel.validTag("v1/evil"))throw new AssertionError("tag");
  if(!"0.7-alpha".equals(ReleaseChannel.versionFor("Fw-downloadable","nz.co.fordwalls.fwfleet","fleet-v0.7-alpha")))throw new AssertionError("Fleet tag");
  if(ReleaseChannel.versionFor("Fw-downloadable","nz.co.fordwalls.fwfleet","collections-updates")!=null||ReleaseChannel.versionFor("Fw-downloadable","nz.co.fordwalls.fwfleet","v0.7-alpha")!=null||ReleaseChannel.versionFor("Fw-downloadable","nz.co.fordwalls.collections","fleet-v0.7-alpha")!=null||ReleaseChannel.versionFor("Fw-Fuel","nz.co.fordwalls.fwfuel","fleet-v0.7-alpha")!=null)throw new AssertionError("Shared channel isolation");
  if(!"1.1".equals(ReleaseChannel.sharedVersion("example","example-v1.1"))||ReleaseChannel.sharedVersion("example","fleet-v1.1")!=null||ReleaseChannel.sharedVersion("collections","collections-v1.1")!=null)throw new AssertionError("Shared future app isolation");
  System.out.println("Stable and preview channel tests passed");
 }
}
