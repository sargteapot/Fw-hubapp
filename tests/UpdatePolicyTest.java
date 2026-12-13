package nz.co.fordwalls.hub;
public class UpdatePolicyTest {
 public static void main(String[] args){
  if(UpdatePolicy.needsDirect(false)||!UpdatePolicy.needsDirect(true))throw new AssertionError("signed feed must not depend on direct API");
  if(!UpdatePolicy.candidate(13,14,36,26,true))throw new AssertionError("newer supported release");
  if(UpdatePolicy.candidate(14,14,36,26,true)||UpdatePolicy.candidate(14,13,36,26,true)||UpdatePolicy.candidate(13,14,25,26,true)||UpdatePolicy.candidate(13,14,36,26,false))throw new AssertionError("ineligible update");
  System.out.println("Signed catalogue update policy tests passed");
 }
}
